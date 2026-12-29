package com.norday.core.controller;

import com.norday.core.exception.PeticionInvalidaException;
import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.model.dto.ConvertirInvitadoRequest;
import com.norday.core.model.dto.ResultadoLoginGoogle;
import com.norday.core.security.ControladorAutorizado;
import com.norday.core.service.DispositivoService;
import com.norday.core.service.ExportacionDatosService;
import com.norday.core.service.OrigenInstalacionService;
import com.norday.core.service.PreferenciasService;
import com.norday.core.service.RecuperacionService;
import com.norday.core.service.SegundoPlano;
import com.norday.core.service.SesionService;
import com.norday.core.service.UsoAppService;
import com.norday.core.service.UsuarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import java.util.Collections;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController extends ControladorAutorizado {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(UsuarioController.class);

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private SesionService sesionService;

    @Autowired
    private SegundoPlano segundoPlano;

    @Autowired
    private RecuperacionService recuperacionService;

    @Autowired
    private PreferenciasService preferenciasService;

    @Autowired
    private ExportacionDatosService exportacionDatosService;

    @Autowired
    private OrigenInstalacionService origenInstalacionService;

    @Autowired
    private DispositivoService dispositivoService;

    @Autowired
    private UsoAppService usoAppService;

    /**
     * La app desde la que se crea una cuenta (cabecera X-Norday-App), para su
     * correo de bienvenida (T-230): sin cabecera, o con una que no se conoce,
     * Norday Habits. Un alta nunca se rechaza por la cabecera.
     */
    private static String appDelAlta(String cabeceraApp) {
        String app = AppNorday.deCabecera(cabeceraApp);
        return app == null ? AppNorday.SIN_CABECERA : app;
    }

    @PostMapping("/registro")
    public ResponseEntity<?> registrar(@Valid @RequestBody Usuario usuario,
                                       BindingResult result,
                                       @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp) {
        if (result.hasErrors()) {
            String errores = result.getFieldErrors().stream()
                    .map(e -> e.getField() + ": " + e.getDefaultMessage())
                    .collect(java.util.stream.Collectors.joining(", "));
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errores);
        }
        usuarioService.registrar(usuario, appDelAlta(cabeceraApp));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body("Usuario registrado correctamente");
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Usuario usuario) {
        // Este catch se conserva a propósito: el login siempre debe devolver
        // 401 en cualquier fallo de credenciales, no el 400 por defecto del
        // manejador global. Y siempre con el mismo texto, sin decir el motivo.
        try {
            Usuario encontrado = usuarioService.login(
                    usuario.getEmail(), usuario.getContrasena());
            usuarioService.asegurarIdentidadSiProcede(encontrado);
            String token = sesionService.tokenPara(encontrado);
            return ResponseEntity.ok(payloadSesion(encontrado, token, null));
        } catch (RuntimeException e) {
            if (!(e instanceof PeticionInvalidaException)) {
                log.error("Fallo inesperado en el login", e);
            }
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(UsuarioService.CREDENCIALES_MAL);
        }
    }

    @PostMapping("/login-google")
    public ResponseEntity<?> loginGoogle(@RequestBody Map<String, String> body,
                                         @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp) {
        try {
            String idTokenString = body.get("idToken");

            GoogleIdToken idToken = verificarTokenGoogle(idTokenString);
            if (idToken == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token de Google inválido");
            }

            GoogleIdToken.Payload payload = idToken.getPayload();
            String email = payload.getEmail();
            String nombre = (String) payload.get("name");

            ResultadoLoginGoogle resultado = usuarioService.loginConGoogle(email, nombre, appDelAlta(cabeceraApp));
            Usuario usuario = resultado.usuario();
            // Se llama también para usuarios nuevos: la ventana de gracia de
            // 24h los descarta sola, así no hay que distinguir el caso aquí.
            usuarioService.asegurarIdentidadSiProcede(usuario);
            String token = sesionService.tokenPara(usuario);

            return ResponseEntity.ok(payloadSesion(usuario, token, resultado.esNuevo()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Error al verificar token de Google");
        }
    }

    /** Verifica un idToken de Google (audiencia de la app). null si no es válido; puede lanzar. */
    private GoogleIdToken verificarTokenGoogle(String idTokenString) throws Exception {
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList(
                        "1086143132391-vprrrjr7s3u12q544flm2tclllj61ami.apps.googleusercontent.com"))
                .build();
        GoogleIdToken idToken = verifier.verify(idTokenString);
        // Un correo que Google dice que no ha comprobado no prueba de quién es.
        if (idToken != null && Boolean.FALSE.equals(idToken.getPayload().getEmailVerified())) {
            return null;
        }
        return idToken;
    }

    @Autowired
    private jakarta.validation.Validator validador;

    @PostMapping("/{id}/convertir")
    public ResponseEntity<?> convertir(@PathVariable int id,
                                       @RequestBody ConvertirInvitadoRequest body,
                                       Authentication authentication,
                                       @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        ConvertirInvitadoRequest limpio = new ConvertirInvitadoRequest(
                body.nombre() == null || body.nombre().isBlank() ? null : body.nombre().trim(),
                body.email() == null ? null : body.email().trim(),
                body.contrasena());
        var errores = validador.validate(limpio);
        if (!errores.isEmpty()) {
            String texto = errores.stream()
                    .map(e -> e.getPropertyPath() + ": " + e.getMessage())
                    .sorted()
                    .collect(java.util.stream.Collectors.joining(", "));
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(texto);
        }
        Usuario usuario = usuarioService.convertirInvitado(
                id, limpio.nombre(), limpio.email(), limpio.contrasena(), appDelAlta(cabeceraApp));
        return respuestaConversion(usuario);
    }

    @PostMapping("/{id}/convertir-google")
    public ResponseEntity<?> convertirGoogle(@PathVariable int id,
                                             @RequestBody Map<String, String> body,
                                             Authentication authentication,
                                             @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        GoogleIdToken idToken = null;
        try {
            String texto = body == null ? null : body.get("idToken");
            if (texto != null) {
                idToken = verificarTokenGoogle(texto);
            }
        } catch (Exception e) {
            idToken = null;
        }
        // 400 y no 401: la petición lleva la sesión del invitado y la app
        // trata cualquier 401 con sesión como «sesión caducada».
        if (idToken == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Token de Google inválido");
        }
        GoogleIdToken.Payload payload = idToken.getPayload();
        Usuario usuario = usuarioService.convertirInvitadoConGoogle(
                id, payload.getEmail(), (String) payload.get("name"), appDelAlta(cabeceraApp));
        return respuestaConversion(usuario);
    }

    /**
     * Juntar (T-213): el invitado {id} entra en la cuenta de ese correo y lo
     * suyo pasa a ella. Ver docs/funcionamiento/cuenta-invitado.md, «Juntar».
     */
    @PostMapping("/{id}/juntar")
    public ResponseEntity<?> juntar(@PathVariable int id,
                                    @RequestBody Map<String, String> body,
                                    Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        String email = body == null ? null : body.get("email");
        String contrasena = body == null ? null : body.get("contrasena");
        Usuario usuario = usuarioService.juntarInvitado(id, email, contrasena);
        return respuestaConversion(usuario);
    }

    /** Igual que {@link #juntar}, con el correo que verifica Google. */
    @PostMapping("/{id}/juntar-google")
    public ResponseEntity<?> juntarGoogle(@PathVariable int id,
                                          @RequestBody Map<String, String> body,
                                          Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        GoogleIdToken idToken = null;
        try {
            String texto = body == null ? null : body.get("idToken");
            if (texto != null) {
                idToken = verificarTokenGoogle(texto);
            }
        } catch (Exception e) {
            idToken = null;
        }
        // 400 y no 401, como en convertir-google.
        if (idToken == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Token de Google inválido");
        }
        Usuario usuario = usuarioService.juntarInvitadoConGoogle(id, idToken.getPayload().getEmail());
        return respuestaConversion(usuario);
    }

    private ResponseEntity<?> respuestaConversion(Usuario usuario) {
        String token = sesionService.tokenPara(usuario);
        return ResponseEntity.ok(payloadSesion(usuario, token, null));
    }

    // 40-72 caracteres: BCrypt solo lee 72 bytes. La app manda 43 (32 bytes en base64url).
    private static final java.util.regex.Pattern SECRETO_INVITADO =
            java.util.regex.Pattern.compile("[A-Za-z0-9_-]{40,72}");

    @PostMapping("/invitado")
    public ResponseEntity<?> crearInvitado(@RequestBody Map<String, Object> body) {
        Object secreto = body == null ? null : body.get("secreto");
        if (!(secreto instanceof String s) || !SECRETO_INVITADO.matcher(s).matches()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body("El secreto debe tener entre 40 y 72 caracteres de A-Z, a-z, 0-9, _ y -");
        }
        Usuario invitado = usuarioService.crearInvitado(s);
        usuarioService.asegurarIdentidadSiProcede(invitado);
        String token = sesionService.tokenPara(invitado);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(payloadSesion(invitado, token, true));
    }

    @PostMapping("/invitado/entrar")
    public ResponseEntity<?> entrarInvitado(@RequestBody Map<String, Object> body) {
        // Mismo 401 y mismo cuerpo en cualquier fallo, para no dar pistas.
        Object id = body == null ? null : body.get("usuarioId");
        Object secreto = body == null ? null : body.get("secreto");
        Usuario invitado = null;
        if (id instanceof Number n && secreto instanceof String s) {
            invitado = usuarioService.entrarInvitado(n.intValue(), s);
        }
        if (invitado == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Credenciales no válidas");
        }
        usuarioService.asegurarIdentidadSiProcede(invitado);
        String token = sesionService.tokenPara(invitado);
        return ResponseEntity.ok(payloadSesion(invitado, token, null));
    }

    @PostMapping("/recuperar")
    public ResponseEntity<?> recuperarContrasena(@RequestBody Map<String, String> body) {
        // En segundo plano: ni la respuesta ni lo que tarda dicen si hay una
        // cuenta con ese correo.
        String email = body.get("email");
        segundoPlano.lanzar("código de recuperación", () -> recuperacionService.solicitarCodigo(email));
        return ResponseEntity.ok(
                "Si el email está registrado, recibirás un código de recuperación");
    }

    @PostMapping("/restablecer")
    public ResponseEntity<?> restablecerContrasena(@RequestBody Map<String, String> body) {
        recuperacionService.restablecerContrasena(
                body.get("email"),
                body.get("codigo"),
                body.get("contrasenaNueva")
        );
        return ResponseEntity.ok("Contraseña restablecida correctamente");
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(@PathVariable int id,
                                         Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(id);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body("Usuario no encontrado");
        }
        return ResponseEntity.ok(Map.of(
                "usuarioId", usuario.getUsuarioId(),
                "nombre", usuario.getNombre(),
                "username", usuario.getUsername(),
                "email", usuario.getEmail(),
                "idioma", usuario.getIdioma(),
                "zonaHoraria", usuario.getZonaHoraria()
        ));
    }

    /**
     * Portabilidad de datos del RGPD (art. 20). Devuelve todo lo que
     * guardamos del usuario en un JSON descargable.
     */
    @GetMapping("/{id}/exportar")
    public ResponseEntity<?> exportarDatos(@PathVariable int id,
                                           Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        Map<String, Object> datos = exportacionDatosService.exportar(id);
        String nombreArchivo = "norday-datos-" + id + "-"
                + java.time.LocalDate.now() + ".json";
        return ResponseEntity.ok()
                .header("Content-Disposition",
                        "attachment; filename=\"" + nombreArchivo + "\"")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(datos);
    }

    /** Las apps del ecosistema que usa el usuario, de la más antigua a la más reciente. */
    @GetMapping("/{id}/apps")
    public ResponseEntity<?> apps(@PathVariable int id, Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        List<Map<String, Object>> apps = usoAppService.appsDe(id).stream()
                .map(uso -> Map.<String, Object>of(
                        "app", uso.getApp(),
                        "primerUso", uso.getPrimerUso().toString(),
                        "ultimoUso", uso.getUltimoUso().toString()))
                .toList();
        return ResponseEntity.ok(apps);
    }

    // ── Preferencias: idioma y zona horaria ────────────────
    @GetMapping("/{id}/preferencias")
    public ResponseEntity<?> obtenerPreferencias(@PathVariable int id,
                                                 Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(id);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        return ResponseEntity.ok(Map.of(
                "idioma", usuario.getIdioma(),
                "zonaHoraria", usuario.getZonaHoraria(),
                "avisosApp", usuario.isAvisosApp()
        ));
    }

    /**
     * Cada campo es opcional: se envía solo el que se quiere cambiar; ausente
     * o null es «sin cambio». El cuerpo es Map&lt;String, Object&gt; porque
     * {@code avisosApp} es booleano y la APK ya instalada sigue mandando solo
     * textos (idioma, zonaHoraria).
     */
    @PutMapping("/{id}/preferencias")
    public ResponseEntity<?> actualizarPreferencias(@PathVariable int id,
                                                    @RequestBody Map<String, Object> body,
                                                    Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        Usuario usuario = preferenciasService.actualizar(id,
                PreferenciasService.texto(body.get("idioma"), "idioma"),
                PreferenciasService.texto(body.get("zonaHoraria"), "zonaHoraria"),
                PreferenciasService.booleano(body.get("avisosApp"), "avisosApp"));
        return ResponseEntity.ok(Map.of(
                "idioma", usuario.getIdioma(),
                "zonaHoraria", usuario.getZonaHoraria(),
                "avisosApp", usuario.isAvisosApp()
        ));
    }

    /**
     * Payload común de sesión (login normal y Google). esNuevo solo viaja
     * cuando el llamador lo aporta: el login normal no lo incluye.
     */
    private Map<String, Object> payloadSesion(Usuario usuario, String token, Boolean esNuevo) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("token", token);
        payload.put("usuarioId", usuario.getUsuarioId());
        payload.put("nombre", usuario.getNombre());
        payload.put("username", usuario.getUsername());
        payload.put("email", usuario.getEmail());
        payload.put("proveedorAuth", usuario.getProveedorAuth());
        payload.put("idioma", usuario.getIdioma());
        payload.put("zonaHoraria", usuario.getZonaHoraria());
        if (esNuevo != null) {
            payload.put("esNuevo", esNuevo);
        }
        return payload;
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable int id,
                                        @RequestBody Usuario usuario,
                                        Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        usuario.setUsuarioId(id);
        usuarioService.actualizarPerfil(usuario);
        return ResponseEntity.ok("Usuario actualizado correctamente");
    }

    @PutMapping("/{id}/contrasena")
    public ResponseEntity<?> cambiarContrasena(@PathVariable int id,
                                               @RequestBody Map<String, String> body,
                                               @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp,
                                               Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.cambiarContrasena(id,
                body.get("contrasenaActual"),
                body.get("contrasenaNueva"),
                AppNorday.deCabecera(cabeceraApp));
        // Todas las sesiones se han cerrado, también esta: aquí va la nueva. La
        // app que aún no la lea (las publicadas ignoran el cuerpo) vuelve a
        // pedir la contraseña.
        return ResponseEntity.ok(payloadSesion(usuario, sesionService.tokenPara(usuario), null));
    }

    /**
     * Token de notificaciones de la app que llama, según la cabecera
     * X-Norday-App: cada app tiene el suyo (FCM da uno por instancia de app).
     * Sin cabecera, o vacía, es Norday Habits: la APK ya instalada no la
     * manda. Una app que el backend no conoce recibe 400 y no se guarda nada,
     * para no dejar un token donde no se lee ni pisar el de otra app.
     * Lo mismo que en los catálogos: cabecera opcional
     * (@RequestHeader required=false, que da null si falta,
     * https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/bind/annotation/RequestHeader.html#required()).
     */
    @PutMapping("/{id}/fcm-token")
    public ResponseEntity<?> actualizarFcmToken(@PathVariable int id,
                                                @RequestBody Map<String, String> body,
                                                @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp,
                                                Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        String appId = AppNorday.deCabecera(cabeceraApp);
        if (appId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("App desconocida");
        }
        dispositivoService.registrarToken(id, appId, body.get("fcmToken"));
        return ResponseEntity.ok("Token FCM actualizado correctamente");
    }

    /**
     * Al cerrar sesión, la app quita su token de avisos para que los de esta
     * cuenta dejen de llegar a ese móvil. Solo si sigue siendo ese token y
     * solo el de esa app (la cabecera, igual que en el PUT): la cuenta guarda
     * el token del último móvil que lo registró, y cerrar sesión en un móvil
     * viejo no puede quitar el del nuevo. Si no coincide, o no hay, no cambia
     * nada y responde igual (204).
     *
     * POST con el token en el cuerpo y no en la URL, porque la URL acaba en
     * los registros de Caddy.
     */
    @PostMapping("/{id}/fcm-token/quitar")
    public ResponseEntity<?> quitarFcmToken(@PathVariable int id,
                                            @RequestBody Map<String, String> body,
                                            @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp,
                                            Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        String appId = AppNorday.deCabecera(cabeceraApp);
        if (appId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("App desconocida");
        }
        String fcmToken = body.get("fcmToken");
        if (fcmToken == null || fcmToken.isBlank()) {
            throw new IllegalArgumentException("Falta el campo fcmToken");
        }
        dispositivoService.olvidarToken(id, appId, fcmToken);
        return ResponseEntity.noContent().build();
    }

    /**
     * Origen de la instalación (Install Referrer de Google Play). La app lo
     * envía una sola vez; el primero manda y las llamadas siguientes no
     * cambian nada. Un referrer vacío es válido («instalación sin campaña»).
     */
    @PutMapping("/{id}/origen")
    public ResponseEntity<?> registrarOrigen(@PathVariable int id,
                                             @RequestBody Map<String, String> body,
                                             Authentication authentication) {
        if (!esElUsuarioAutenticado(id, authentication)) {
            return prohibido();
        }
        if (!body.containsKey("referrer")) {
            throw new IllegalArgumentException("Falta el campo referrer");
        }
        origenInstalacionService.registrar(id, body.get("referrer"));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> eliminar(@PathVariable int id,
                                      Authentication authentication) {
        // El {id} de la URL lo elige el cliente: no prueba nada. Quien eres lo
        // dice el token y solo el token. Sin esta comprobación, cualquier
        // usuario con sesión válida podía borrar otra cuenta cambiando el número.
        if (!esElUsuarioAutenticado(id, authentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("No puedes eliminar la cuenta de otro usuario");
        }
        usuarioService.eliminarCuenta(id);
        return ResponseEntity.ok("Usuario eliminado correctamente");
    }

    // ── Autorización ───────────────────────────────────────
    // Todos los endpoints con {id} son de uso exclusivo del propio usuario:
    // no existe rol de administrador en el proyecto (el token no lleva
    // authorities y Usuario no tiene campo de rol), así que nadie tiene
    // motivo legítimo para operar sobre el {id} de otro.

    @Override
    protected String mensajeProhibido() {
        return "Solo puedes operar sobre tu propia cuenta";
    }
}
