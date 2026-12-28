package com.norday.core.service;

import com.norday.core.exception.ConflictoException;
import com.norday.core.exception.PeticionInvalidaException;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.model.dto.ResultadoLoginGoogle;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.gamificacion.service.MotorLogrosService;
import com.norday.gamificacion.service.ProductoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UsuarioService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(UsuarioService.class);

    /**
     * Mientras el usuario está dentro de esta ventana se da por hecho que el
     * onboarding sigue en curso y la red de seguridad no interviene: si
     * disparase antes de que elija, la guarda de una-sola-identidad
     * rechazaría luego su elección y se quedaría con la que no pidió.
     */
    private static final Duration GRACIA_ONBOARDING = Duration.ofHours(24);

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CorreoBienvenidaService correoBienvenidaService;

    @Autowired
    private SesionService sesionService;

    @Autowired
    private DispositivoService dispositivoService;

    @Autowired
    private SegundoPlano segundoPlano;

    @Autowired
    private EmailService emailService;

    @Autowired
    private TextosService textosService;

    /**
     * Si cambiar el correo exige la contraseña. Apagado mientras haya apps
     * publicadas que no la mandan (ver {@link #cambiarCorreo}).
     */
    @Value("${norday.cuenta.correo-pide-contrasena:false}")
    private boolean correoPideContrasena;

    @Autowired
    private MotorLogrosService motorLogrosService;

    @Autowired
    private ProductoService productoService;

    /** Spring recolecta aquí todas las implementaciones registradas. */
    @Autowired
    private List<LimpiadorDatosUsuario> limpiadores;

    @Autowired
    private List<FusionadorDatosUsuario> fusionadores;

    /** Desde Norday Habits (sin app): el correo de bienvenida de Habits. */
    @Transactional
    public void registrar(Usuario usuario) {
        registrar(usuario, AppNorday.SIN_CABECERA);
    }

    /** {@code app}: desde qué app se crea la cuenta; decide el correo de bienvenida (T-230). */
    @Transactional
    public void registrar(Usuario usuario, String app) {
        if (usuarioDAO.findByEmail(usuario.getEmail()) != null) {
            throw new ConflictoException("Ya existe un usuario con ese email");
        }
        if (usuarioDAO.findByUsername(usuario.getUsername()) != null) {
            throw new ConflictoException("Ya existe un usuario con ese username");
        }
        usuario.setProveedorAuth("LOCAL");
        usuario.setFechaRegistro(LocalDateTime.now(ZoneOffset.UTC));
        usuario.setContrasena(passwordEncoder.encode(usuario.getContrasena()));
        usuarioDAO.save(usuario);

        enviarBienvenidaSilenciosa(usuario, app);
    }

    // Envía el email de bienvenida sin bloquear el flujo si falla (SMTP caído,
    // credenciales mal configuradas, etc.). El fallo queda registrado como
    // advertencia para poder detectar problemas sistemáticos de envío.
    private void enviarBienvenidaSilenciosa(Usuario usuario, String app) {
        try {
            // El motor dispara el envío; el texto lo pone el bundle de la app
            // desde la que se crea la cuenta, no esta clase.
            correoBienvenidaService.enviar(usuario, app);
        } catch (Exception e) {
            log.warn("Error al enviar email de bienvenida a {}: {}", usuario.getEmail(), e.getMessage());
        }
    }

    /**
     * Red de seguridad de identidad. Public y llamada desde el controlador a
     * propósito: NO debe ejecutarse dentro de una transacción ajena. Si se
     * llamase desde loginConGoogle (@Transactional), asegurarIdentidad se
     * uniría a esa transacción y cualquier fallo suyo la marcaría como
     * rollback-only — el catch de aquí se tragaría la excepción pero el
     * commit reventaría después, devolviendo un 401 de Google por un fallo
     * de identidad. Fuera de transacción, el catch sí protege de verdad.
     */
    public void asegurarIdentidadSiProcede(Usuario usuario) {
        if (usuario.getFechaRegistro() != null
                && usuario.getFechaRegistro().isAfter(
                        LocalDateTime.now(ZoneOffset.UTC).minus(GRACIA_ONBOARDING))) {
            return;
        }
        // Nunca puede tumbar un login: mismo criterio que el email de bienvenida.
        try {
            productoService.asegurarIdentidad(usuario);
        } catch (Exception e) {
            log.warn("Red de seguridad de identidad falló para el usuario {}: {}",
                    usuario.getUsuarioId(), e.getMessage());
        }
    }

    /** Lo que se contesta a quien no entra, sea cual sea el motivo. */
    public static final String CREDENCIALES_MAL = "Correo o contraseña incorrectos";

    public Usuario login(String email, String contrasena) {
        Usuario usuario = usuarioDAO.findByEmail(email);
        if (!entraConContrasena(usuario, contrasena)) {
            throw new PeticionInvalidaException(CREDENCIALES_MAL);
        }
        return usuario;
    }

    /** El hash de una contraseña que no es de nadie; se calcula la primera vez que hace falta. */
    private volatile String hashDeNadie;

    /**
     * ¿Es la contraseña de esa cuenta? Una de Google o un invitado no entran
     * con contraseña. Sin cuenta que comprobar se compara igual, con el hash de
     * nadie: si no, contestar en 4 ms en vez de en 80 decía que el correo no
     * existe.
     */
    private boolean entraConContrasena(Usuario usuario, String contrasena) {
        boolean tieneContrasena = usuario != null
                && !Usuario.PROVEEDOR_INVITADO.equals(usuario.getProveedorAuth())
                && !"GOOGLE".equals(usuario.getProveedorAuth());
        if (!tieneContrasena && hashDeNadie == null) {
            hashDeNadie = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
        }
        boolean casa = passwordEncoder.matches(contrasena == null ? "" : contrasena,
                tieneContrasena ? usuario.getContrasena() : hashDeNadie);
        return tieneContrasena && casa;
    }

    private static final int MAX_INTENTOS_USERNAME_INVITADO = 5;

    /**
     * Crea una cuenta de invitado: un usuario más, con valores de relleno que
     * cumplen las validaciones de Usuario y sin correo de bienvenida. El
     * secreto se guarda con hash. Ver docs/funcionamiento/cuenta-invitado.md.
     */
    @Transactional
    public Usuario crearInvitado(String secreto) {
        String username = null;
        for (int i = 0; i < MAX_INTENTOS_USERNAME_INVITADO; i++) {
            String candidato = "invitado_" + java.util.UUID.randomUUID()
                    .toString().replace("-", "").substring(0, 8);
            if (usuarioDAO.findByUsername(candidato) == null) {
                username = candidato;
                break;
            }
        }
        if (username == null) {
            throw new ConflictoException("No se pudo crear la cuenta de invitado");
        }
        String email = "invitado-" + java.util.UUID.randomUUID().toString().replace("-", "")
                + "@norday.invalid";
        Usuario invitado = new Usuario("Invitado", username, email,
                passwordEncoder.encode(java.util.UUID.randomUUID().toString()));
        invitado.setProveedorAuth(Usuario.PROVEEDOR_INVITADO);
        invitado.setSecretoInvitado(passwordEncoder.encode(secreto));
        invitado.setFechaRegistro(LocalDateTime.now(ZoneOffset.UTC));
        usuarioDAO.save(invitado);
        return invitado;
    }

    private static final int MAX_INTENTOS_USERNAME_CONVERSION = 5;

    /** Convierte un invitado en cuenta con correo y contraseña. Misma fila, sin mover datos. */
    @Transactional
    public Usuario convertirInvitado(int usuarioId, String nombre, String email, String contrasena) {
        return convertirInvitado(usuarioId, nombre, email, contrasena, AppNorday.SIN_CABECERA);
    }

    /** Igual, con la app desde la que se guarda la cuenta (el correo de bienvenida, T-230). */
    @Transactional
    public Usuario convertirInvitado(int usuarioId, String nombre, String email, String contrasena, String app) {
        Usuario usuario = convertirEnLaMismaFila(usuarioId, nombre, email, "LOCAL",
                passwordEncoder.encode(contrasena), false);
        enviarBienvenidaSilenciosa(usuario, app);
        return usuario;
    }

    /** Igual, con los datos que da Google; concede el logro de alta con Google en la misma transacción. */
    @Transactional
    public Usuario convertirInvitadoConGoogle(int usuarioId, String email, String nombre) {
        return convertirInvitadoConGoogle(usuarioId, email, nombre, AppNorday.SIN_CABECERA);
    }

    @Transactional
    public Usuario convertirInvitadoConGoogle(int usuarioId, String email, String nombre, String app) {
        Usuario usuario = convertirEnLaMismaFila(usuarioId, nombre, email, "GOOGLE",
                passwordEncoder.encode(java.util.UUID.randomUUID().toString()), true);
        enviarBienvenidaSilenciosa(usuario, app);
        return usuario;
    }

    private Usuario convertirEnLaMismaFila(int usuarioId, String nombre, String email,
                                           String proveedor, String contrasenaConHash,
                                           boolean evaluarLogroGoogle) {
        // Usuario bloqueado y releído antes de decidir nada (ver IUsuarioDAO.bloquearYReleer).
        Usuario usuario = usuarioDAO.bloquearYReleer(usuarioId);
        if (usuario == null) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
        if (!Usuario.PROVEEDOR_INVITADO.equals(usuario.getProveedorAuth())) {
            throw new ConflictoException("Esta cuenta ya está registrada");
        }
        if (email == null || email.isBlank()) {
            throw new ConflictoException("Ya existe un usuario con ese email");
        }
        email = email.trim();
        Usuario otro = usuarioDAO.findByEmail(email);
        if (otro != null && otro.getUsuarioId() != usuario.getUsuarioId()) {
            throw new ConflictoException("Ya existe un usuario con ese email");
        }

        String parteLocal = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        String nombreFinal = nombre == null ? "" : nombre.trim();
        if (nombreFinal.isEmpty()) {
            nombreFinal = parteLocal.trim();
        }
        if (nombreFinal.length() > 100) {
            nombreFinal = nombreFinal.substring(0, 100).trim();
        }
        if (nombreFinal.length() < 2) {
            nombreFinal = "Norday";
        }

        String base = parteLocal.length() > 40 ? parteLocal.substring(0, 40) : parteLocal;
        String username = null;
        for (int i = 0; i < MAX_INTENTOS_USERNAME_CONVERSION; i++) {
            String candidato = base + "_" + String.format("%04d",
                    java.util.concurrent.ThreadLocalRandom.current().nextInt(10000));
            if (usuarioDAO.findByUsername(candidato) == null) {
                username = candidato;
                break;
            }
        }
        if (username == null) {
            throw new ConflictoException("No se pudo crear el nombre de usuario");
        }

        usuario.setEmail(email);
        usuario.setContrasena(contrasenaConHash);
        usuario.setProveedorAuth(proveedor);
        usuario.setSecretoInvitado(null);
        usuario.setNombre(nombreFinal);
        usuario.setUsername(username);
        usuarioDAO.update(usuario);

        if (evaluarLogroGoogle) {
            motorLogrosService.evaluarTrasLoginGoogle(usuario);
        }
        return usuario;
    }

    /** El invitado que casa con id y secreto, o null (sin distinguir el motivo). */
    /**
     * Juntar (T-213): el invitado {@code invitadoId} quiere guardarse con un
     * correo que ya tiene cuenta. Si la contraseña es la de esa cuenta, todo
     * lo del invitado pasa a ella (cada módulo con su
     * {@link FusionadorDatosUsuario}) y el invitado se borra. Devuelve la
     * cuenta. Ver docs/funcionamiento/cuenta-invitado.md, «Juntar».
     *
     * <p>No es invitado: 409. Correo o contraseña que no valen, una cuenta de
     * Google, otro invitado o él mismo: 400 (no 401: la petición lleva la sesión
     * del invitado y la app trata un 401 con sesión como sesión caducada).
     */
    @Transactional
    public Usuario juntarInvitado(int invitadoId, String email, String contrasena) {
        Usuario destino = email == null ? null : usuarioDAO.findByEmail(email.trim());
        // Como el login: un invitado o una cuenta de Google no entran con
        // contraseña (la de Google, por juntar-google).
        if (!entraConContrasena(destino, contrasena)) {
            throw new PeticionInvalidaException(CREDENCIALES_MAL);
        }
        return juntar(invitadoId, destino.getUsuarioId());
    }

    /**
     * Igual que {@link #juntarInvitado}, con el correo que ha verificado Google
     * (la cuenta puede ser de Google o de correo: Google prueba que el correo
     * es suyo). Sin cuenta con ese correo: 400 (para eso está convertir-google).
     * Si era de correo, pasa a Google, como al entrar ({@link #pasarAGoogle}).
     */
    @Transactional
    public Usuario juntarInvitadoConGoogle(int invitadoId, String email) {
        Usuario destino = email == null ? null : usuarioDAO.findByEmail(email);
        if (destino == null) {
            throw new PeticionInvalidaException("No hay ninguna cuenta con ese correo");
        }
        Usuario cuenta = juntar(invitadoId, destino.getUsuarioId());
        pasarAGoogle(cuenta);
        return cuenta;
    }

    private Usuario juntar(int invitadoId, int destinoId) {
        if (invitadoId == destinoId) {
            throw new PeticionInvalidaException("Correo o contraseña incorrectos");
        }
        // Las dos filas, bloqueadas en orden de id: dos uniones cruzadas a la
        // vez no se abrazan (ver IUsuarioDAO.bloquear).
        int primero = Math.min(invitadoId, destinoId);
        int segundo = Math.max(invitadoId, destinoId);
        Usuario a = usuarioDAO.bloquearYReleer(primero);
        Usuario b = usuarioDAO.bloquearYReleer(segundo);
        Usuario invitado = primero == invitadoId ? a : b;
        Usuario destino = primero == invitadoId ? b : a;
        if (invitado == null) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
        if (!Usuario.PROVEEDOR_INVITADO.equals(invitado.getProveedorAuth())) {
            throw new ConflictoException("Esta cuenta ya está registrada");
        }
        if (destino == null || Usuario.PROVEEDOR_INVITADO.equals(destino.getProveedorAuth())) {
            throw new PeticionInvalidaException("Correo o contraseña incorrectos");
        }
        for (FusionadorDatosUsuario fusionador : fusionadores) {
            fusionador.fusionar(invitado, destino);
        }
        // Lo que no ha pasado (lo repetido, lo puesto y el Nori del invitado,
        // sus preferencias) se borra con él.
        eliminarCuenta(invitadoId);
        log.info("Invitado {} juntado con la cuenta {}", invitadoId, destinoId);
        return destino;
    }

    public Usuario entrarInvitado(int usuarioId, String secreto) {
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null
                || !Usuario.PROVEEDOR_INVITADO.equals(usuario.getProveedorAuth())
                || usuario.getSecretoInvitado() == null
                || !passwordEncoder.matches(secreto, usuario.getSecretoInvitado())) {
            return null;
        }
        return usuario;
    }

    /**
     * Una cuenta de correo en la que entra su dueño con Google pasa a ser de
     * Google: deja de valer la contraseña y se cierran las sesiones que había.
     * El alta no comprueba que el correo sea de quien lo pone, y Google sí: si
     * la creó otro, aquí se queda fuera. Con el usuario ya bloqueado.
     */
    private void pasarAGoogle(Usuario usuario) {
        if ("GOOGLE".equals(usuario.getProveedorAuth())) {
            return;
        }
        usuario.setProveedorAuth("GOOGLE");
        dispositivoService.olvidarAlCerrarSesiones(usuario, null);
        usuarioDAO.update(usuario);
        sesionService.cerrarTodas(usuario.getUsuarioId());
    }

    @Transactional
    public ResultadoLoginGoogle loginConGoogle(String email, String nombre) {
        return loginConGoogle(email, nombre, AppNorday.SIN_CABECERA);
    }

    /** {@code app}: desde qué app se entra; si la cuenta es nueva, decide el correo de bienvenida (T-230). */
    @Transactional
    public ResultadoLoginGoogle loginConGoogle(String email, String nombre, String app) {
        Usuario usuario = usuarioDAO.findByEmail(email);
        if (usuario != null) {
            // Entrar con Google concede LOGIN_GOOGLE y puede escribir el
            // proveedor: el usuario, bloqueado antes de nada y releído tras el
            // bloqueo (ver IUsuarioDAO.bloquearYReleer), para no pisar lo que
            // otro confirmó entretanto. No lanza: un fallo aquí dejaría el
            // login entero marcado para deshacer.
            usuario = usuarioDAO.bloquearYReleer(usuario.getUsuarioId());
            // Si la cuenta se ha borrado (su baja) mientras se esperaba, o ya
            // no tiene este email, se sigue como si no se hubiera encontrado:
            // un alta nueva, lo mismo que pasaría si el login llegara un
            // momento después. Nunca un token de una cuenta que ya no existe.
            if (usuario != null && !email.equals(usuario.getEmail())) {
                usuario = null;
            }
        }

        if (usuario != null) {
            pasarAGoogle(usuario);
            motorLogrosService.evaluarTrasLoginGoogle(usuario);
            return new ResultadoLoginGoogle(usuario, false);
        }

        // Usuario nuevo vía Google
        String username = email.split("@")[0] + "_" + System.currentTimeMillis() % 10000;
        String contrasenaAleatoria = passwordEncoder.encode(java.util.UUID.randomUUID().toString());

        Usuario nuevoUsuario = new Usuario(nombre, username, email, contrasenaAleatoria);
        nuevoUsuario.setProveedorAuth("GOOGLE");
        nuevoUsuario.setFechaRegistro(LocalDateTime.now(ZoneOffset.UTC));
        usuarioDAO.save(nuevoUsuario);

        enviarBienvenidaSilenciosa(nuevoUsuario, app);

        motorLogrosService.evaluarTrasLoginGoogle(nuevoUsuario);
        return new ResultadoLoginGoogle(nuevoUsuario, true);
    }

    public Usuario buscarPorId(int id) {
        return usuarioDAO.findById(id);
    }

    @Transactional
    public void actualizarPerfil(Usuario usuario) {
        // Editar el perfil concede BIENVENIDO: el usuario, bloqueado antes de
        // leer nada (ver IUsuarioDAO.bloquear), y todo en una transacción,
        // para que el logro no se cuele en lo que mide otra operación suya.
        // Releído tras el bloqueo: la copia que el controlador ya tenía en la
        // sesión puede ser vieja, y guardarla entera pisaba lo confirmado
        // entretanto (las preferencias, el proveedor).
        Usuario existente = usuarioDAO.bloquearYReleer(usuario.getUsuarioId());
        if (existente == null) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }

        // Solo se actualizan los campos editables del perfil.
        // El resto (contrasena, proveedorAuth, fcmToken, fechaRegistro,
        // idioma, zonaHoraria...) se conservan tal cual están en la BD;
        // las preferencias tienen su propio endpoint.
        if (usuario.getNombre() != null) {
            existente.setNombre(usuario.getNombre());
        }
        if (usuario.getUsername() != null
                && !usuario.getUsername().equals(existente.getUsername())) {
            if (usuarioDAO.findByUsername(usuario.getUsername()) != null) {
                throw new ConflictoException("Ya existe un usuario con ese username");
            }
            existente.setUsername(usuario.getUsername());
        }
        if (usuario.getEmail() != null
                && !usuario.getEmail().equals(existente.getEmail())) {
            cambiarCorreo(existente, usuario.getEmail(), usuario.getContrasena());
        }
        usuarioDAO.update(existente);
        motorLogrosService.evaluarTrasActualizarPerfil(existente);
    }

    /**
     * El correo es la llave de la cuenta: con él se recupera la contraseña. Por
     * eso, con la sesión sola no debería bastar. {@code contrasena} es la
     * actual (el campo «contrasena» del cuerpo del PUT). Las apps publicadas no
     * la mandan: sin ella se admite mientras {@code
     * norday.cuenta.correo-pide-contrasena} esté apagada; si llega, tiene que
     * ser la buena. Siempre se avisa a la dirección de antes.
     */
    private void cambiarCorreo(Usuario existente, String nuevo, String contrasena) {
        if ("GOOGLE".equals(existente.getProveedorAuth())) {
            throw new PeticionInvalidaException("Las cuentas de Google no pueden cambiar su email");
        }
        if (Usuario.PROVEEDOR_INVITADO.equals(existente.getProveedorAuth())) {
            // Para ponerle correo a un invitado está convertir.
            throw new PeticionInvalidaException("Una cuenta de invitado no tiene correo que cambiar");
        }
        if (contrasena == null ? correoPideContrasena : !entraConContrasena(existente, contrasena)) {
            throw new PeticionInvalidaException("La contraseña actual no es correcta");
        }
        if (usuarioDAO.findByEmail(nuevo) != null) {
            throw new ConflictoException("Ya existe un usuario con ese email");
        }
        String antes = existente.getEmail();
        java.util.Locale idioma = textosService.localeDe(existente);
        existente.setEmail(nuevo);
        segundoPlano.lanzar("aviso de correo cambiado", () -> emailService.enviarEmail(antes,
                "email.correo.cambiado.asunto", "email.correo.cambiado.cuerpo", idioma));
    }

    /**
     * Cambia la contraseña y cierra todas las sesiones de la cuenta, también la
     * que lo pide (recibe otra). {@code app}, desde la que se cambia: la única
     * que sigue recibiendo avisos.
     */
    @Transactional
    public Usuario cambiarContrasena(int id, String contrasenaActual, String contrasenaNueva, String app) {
        // Bloqueado y releído (ver IUsuarioDAO.bloquearYReleer): se guarda entero.
        Usuario usuario = usuarioDAO.bloquearYReleer(id);
        if (usuario == null) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }

        if ("GOOGLE".equals(usuario.getProveedorAuth())) {
            throw new PeticionInvalidaException("Las cuentas de Google no tienen contraseña propia");
        }

        if (contrasenaActual == null
                || !passwordEncoder.matches(contrasenaActual, usuario.getContrasena())) {
            throw new PeticionInvalidaException("La contraseña actual no es correcta");
        }

        if (contrasenaNueva == null || contrasenaNueva.length() < 6) {
            throw new PeticionInvalidaException("La nueva contraseña debe tener al menos 6 caracteres");
        }

        usuario.setContrasena(passwordEncoder.encode(contrasenaNueva));
        dispositivoService.olvidarAlCerrarSesiones(usuario, app);
        usuarioDAO.update(usuario);
        sesionService.cerrarTodas(id);
        return usuario;
    }

    @Transactional
    public void eliminarCuenta(int id) {
        Usuario usuario = usuarioDAO.findById(id);
        if (usuario == null) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
        // El usuario se bloquea antes que nada de lo que cuelga de él: es el
        // orden de todos los bloqueos (ver IUsuarioDAO.bloquear). Sin esto,
        // los limpiadores bloquean primero las filas que borran y el borrado
        // del usuario llega el último: con una operación que ya tuviera al
        // usuario y esperase a una de esas filas, Postgres abortaría una de
        // las dos por abrazo mortal.
        // Si al conseguir el bloqueo la fila ya no está, otra baja se ha
        // adelantado (un doble toque, un reintento): 404, como si no
        // existiera, en vez de reventar al borrar una fila que ya no está.
        if (!usuarioDAO.bloquear(id)) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }

        // Cada módulo borra lo suyo. El orden entre limpiadores da igual (son
        // árboles de FK independientes que solo apuntan a Usuario); lo que
        // importa es que todos terminen antes de borrar el propio Usuario.
        for (LimpiadorDatosUsuario limpiador : limpiadores) {
            limpiador.limpiar(usuario);
        }

        usuarioDAO.delete(id);
    }
}