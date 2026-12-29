package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.DispositivoService;
import com.norday.core.service.RecuperacionService;
import com.norday.core.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Lo que protege una cuenta (auditoría del 24-dic-2026): las sesiones que se
 * cierran, el cambio de correo, el código de recuperación, los errores que no
 * enseñan la base de datos y el alta. Sin @Transactional: parte pasa en otro
 * hilo (los correos), que no vería lo que el test no ha confirmado. Cada
 * petición con límite va con su IP en X-Forwarded-For.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SeguridadDeLaCuentaTest {

    private static final String CLAVE = "la-de-antes";
    private static final AtomicInteger IP = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JwtUtil jwtUtil;
    @Autowired
    private UsuarioService usuarioService;
    @Autowired
    private RecuperacionService recuperacionService;
    @Autowired
    private IUsuarioDAO usuarioDAO;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DispositivoService dispositivoService;

    @MockitoBean
    private JavaMailSender mailSender;

    private final List<Integer> creados = new ArrayList<>();
    private Usuario ana;

    @BeforeEach
    void crearAna() {
        ana = crear("ana");
        reset(mailSender);
    }

    @AfterEach
    void borrar() {
        exigirContrasena(false);
        for (int id : creados) {
            if (usuarioDAO.findById(id) != null) {
                usuarioService.eliminarCuenta(id);
            }
        }
    }

    private Usuario crear(String nombre) {
        String unico = nombre + "-" + UUID.randomUUID().toString().substring(0, 8);
        Usuario u = new Usuario("Prueba", unico, unico + "@seguridad.test", CLAVE);
        usuarioService.registrar(u);
        creados.add(u.getUsuarioId());
        return u;
    }

    private static String ip() {
        int n = IP.incrementAndGet();
        return "10.120." + n / 250 + "." + n % 250;
    }

    private MvcResult pedir(MockHttpServletRequestBuilder peticion, String token, String cuerpo) throws Exception {
        peticion.header("X-Forwarded-For", ip()).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            peticion.header("Authorization", "Bearer " + token);
        }
        if (cuerpo != null) {
            peticion.content(cuerpo);
        }
        return mockMvc.perform(peticion).andReturn();
    }

    private static int estado(MvcResult r) {
        return r.getResponse().getStatus();
    }

    private JsonNode cuerpo(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private MvcResult login(String email, String contrasena) throws Exception {
        return pedir(post("/api/usuarios/login"), null,
                "{\"email\":\"" + email + "\",\"contrasena\":\"" + contrasena + "\"}");
    }

    private String entrar(Usuario u) throws Exception {
        MvcResult r = login(u.getEmail(), CLAVE);
        assertEquals(200, estado(r));
        return cuerpo(r).get("token").asText();
    }

    private int abrirPerfil(Usuario u, String token) throws Exception {
        return estado(pedir(get("/api/usuarios/" + u.getUsuarioId()), token, null));
    }

    // ── Las sesiones se pueden cerrar ──────────────────────

    @Test
    void alCambiarLaContrasena_lasSesionesDeAntesSeCierran_yLaRespuestaTraeUnaNueva() throws Exception {
        String robado = entrar(ana);
        String deQuienCambia = entrar(ana);

        MvcResult r = pedir(put("/api/usuarios/" + ana.getUsuarioId() + "/contrasena"), deQuienCambia,
                "{\"contrasenaActual\":\"" + CLAVE + "\",\"contrasenaNueva\":\"la-nueva\"}");

        assertEquals(200, estado(r));
        assertEquals(401, abrirPerfil(ana, robado));
        assertEquals(401, abrirPerfil(ana, deQuienCambia));
        assertEquals(200, abrirPerfil(ana, cuerpo(r).get("token").asText()));
    }

    @Test
    void conLaContrasenaActualMal_noSeCierraNada() throws Exception {
        String token = entrar(ana);
        assertEquals(400, estado(pedir(put("/api/usuarios/" + ana.getUsuarioId() + "/contrasena"), token,
                "{\"contrasenaActual\":\"otra\",\"contrasenaNueva\":\"la-nueva\"}")));
        assertEquals(200, abrirPerfil(ana, token));
    }

    @Test
    void alRestablecerLaContrasena_lasSesionesDeAntesSeCierran() throws Exception {
        String robado = entrar(ana);
        recuperacionService.solicitarCodigo(ana.getEmail());

        assertEquals(200, estado(restablecer(codigoDe(ana))));

        assertEquals(401, abrirPerfil(ana, robado));
        assertEquals(200, estado(login(ana.getEmail(), "restablecida")));
    }

    // ── Y con las sesiones, los avisos (28-dic-2026) ───────

    /** El móvil que se ha quedado fuera no sigue leyendo avisos de la cuenta. */
    private void ponerAvisos() {
        dispositivoService.registrarToken(ana.getUsuarioId(), "habitos", "token-habitos");
        dispositivoService.registrarToken(ana.getUsuarioId(), "enfoque", "token-enfoque");
    }

    private String avisosDe(String app) {
        return dispositivoService.tokenDe(ana.getUsuarioId(), app);
    }

    @Test
    void alRestablecerLaContrasena_ningunMovilSigueRecibiendoAvisos() throws Exception {
        ponerAvisos();
        recuperacionService.solicitarCodigo(ana.getEmail());
        assertEquals(200, estado(restablecer(codigoDe(ana))));
        assertNull(avisosDe("habitos"));
        assertNull(avisosDe("enfoque"));
    }

    @Test
    void alPasarAGoogle_ningunMovilSigueRecibiendoAvisos_soloLaPrimeraVez() {
        ponerAvisos();
        usuarioService.loginConGoogle(ana.getEmail(), "Ana");
        assertNull(avisosDe("habitos"));
        assertNull(avisosDe("enfoque"));

        ponerAvisos();
        usuarioService.loginConGoogle(ana.getEmail(), "Ana");
        assertEquals("token-habitos", avisosDe("habitos"));
        assertEquals("token-enfoque", avisosDe("enfoque"));
    }

    @Test
    void alCambiarLaContrasena_soloSigueAvisandoLaAppQueLaCambia() throws Exception {
        String cuerpo = "{\"contrasenaActual\":\"" + CLAVE + "\",\"contrasenaNueva\":\"la-nueva\"}";
        ponerAvisos();
        assertEquals(200, estado(pedir(put("/api/usuarios/" + ana.getUsuarioId() + "/contrasena")
                .header("X-Norday-App", "enfoque"), entrar(ana), cuerpo)));
        assertEquals("token-enfoque", avisosDe("enfoque"));
        assertNull(avisosDe("habitos"));
    }

    @Test
    void unaSesionDeAntesDeEsteCambio_sigueValiendo() throws Exception {
        // Los tokens que ya hay en los móviles no dicen de qué tanda son.
        assertEquals(200, abrirPerfil(ana, jwtUtil.generateToken(ana.getUsuarioId(), ana.getEmail())));
    }

    /**
     * El alta no comprueba que el correo sea de quien lo pone. Cuando su dueño
     * entra con Google, quien creó la cuenta tiene que quedarse fuera.
     */
    @Test
    void alEntrarConGoogleEnUnaCuentaDeCorreo_lasSesionesDeAntesSeCierran_soloLaPrimeraVez() throws Exception {
        String deOtro = entrar(ana);

        usuarioService.loginConGoogle(ana.getEmail(), "Ana");
        assertEquals(401, abrirPerfil(ana, deOtro));

        int tanda = tanda(ana);
        usuarioService.loginConGoogle(ana.getEmail(), "Ana");
        assertEquals(tanda, tanda(ana));
    }

    @Test
    void alJuntarConGoogleEnUnaCuentaDeCorreo_quienLaCreoSeQuedaFuera() throws Exception {
        String deOtro = entrar(ana);
        Usuario invitado = usuarioService.crearInvitado("s".repeat(43));
        creados.add(invitado.getUsuarioId());

        usuarioService.juntarInvitadoConGoogle(invitado.getUsuarioId(), ana.getEmail());

        assertEquals(401, abrirPerfil(ana, deOtro));
        assertEquals(401, estado(login(ana.getEmail(), CLAVE)));
    }

    private int tanda(Usuario u) {
        return jdbc.queryForObject("SELECT version_sesion FROM usuario WHERE usuario_id = ?",
                Integer.class, u.getUsuarioId());
    }

    // ── Cambiar el correo ──────────────────────────────────

    private MvcResult cambiarCorreo(Usuario u, String token, String correo, String contrasena) throws Exception {
        return pedir(put("/api/usuarios/" + u.getUsuarioId()), token,
                "{\"nombre\":\"Prueba\",\"username\":\"" + u.getUsername() + "\",\"email\":\"" + correo + "\""
                        + (contrasena == null ? "" : ",\"contrasena\":\"" + contrasena + "\"") + "}");
    }

    private String correoDe(Usuario u) {
        return jdbc.queryForObject("SELECT email FROM usuario WHERE usuario_id = ?", String.class, u.getUsuarioId());
    }

    @Test
    void cambiarElCorreo_conLaContrasenaMal_noCambiaNada() throws Exception {
        String token = entrar(ana);
        assertEquals(400, estado(cambiarCorreo(ana, token, "nuevo-" + ana.getEmail(), "otra-cosa")));
        assertEquals(ana.getEmail(), correoDe(ana));
    }

    @Test
    void cambiarElCorreo_avisaALaDireccionDeAntes() throws Exception {
        String token = entrar(ana);
        assertEquals(200, estado(cambiarCorreo(ana, token, "nuevo-" + ana.getEmail(), CLAVE)));

        ArgumentCaptor<SimpleMailMessage> correo = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(3000)).send(correo.capture());
        assertArrayEquals(new String[]{ana.getEmail()}, correo.getValue().getTo());
        assertEquals("El correo de tu cuenta de Norday ha cambiado", correo.getValue().getSubject());
    }

    @Test
    void guardarElPerfilSinTocarElCorreo_niPideContrasenaNiAvisa() throws Exception {
        exigirContrasena(true);
        String token = entrar(ana);
        assertEquals(200, estado(cambiarCorreo(ana, token, ana.getEmail(), null)));
        verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
    }

    /** Las apps publicadas no mandan la contraseña: hasta que lo hagan todas, se admite sin ella. */
    @Test
    void sinContrasena_seAdmiteHastaQueSeEncienda() throws Exception {
        String token = entrar(ana);
        assertEquals(200, estado(cambiarCorreo(ana, token, "uno-" + ana.getEmail(), null)));

        exigirContrasena(true);
        assertEquals(400, estado(cambiarCorreo(ana, token, "dos-" + ana.getEmail(), null)));
        assertEquals("uno-" + ana.getEmail(), correoDe(ana));
    }

    private void exigirContrasena(boolean si) {
        Object servicio = AopTestUtils.getUltimateTargetObject(usuarioService);
        ReflectionTestUtils.setField(servicio, "correoPideContrasena", si);
    }

    @Test
    void unInvitado_noSePoneUnCorreoPorElPerfil() throws Exception {
        Usuario invitado = usuarioService.crearInvitado("s".repeat(43));
        creados.add(invitado.getUsuarioId());
        String token = jwtUtil.generateToken(invitado.getUsuarioId(), invitado.getEmail());
        assertEquals(400, estado(cambiarCorreo(invitado, token, "de-otro@seguridad.test", null)));
        assertEquals(invitado.getEmail(), correoDe(invitado));
    }

    // ── El código de recuperación ──────────────────────────

    private MvcResult restablecer(String codigo) throws Exception {
        return pedir(post("/api/usuarios/restablecer"), null, "{\"email\":\"" + ana.getEmail()
                + "\",\"codigo\":\"" + codigo + "\",\"contrasenaNueva\":\"restablecida\"}");
    }

    private String codigoDe(Usuario u) {
        return jdbc.queryForObject("SELECT codigo FROM codigo_recuperacion WHERE email = ? "
                + "ORDER BY codigo_id DESC LIMIT 1", String.class, u.getEmail());
    }

    private static String otroQue(String codigo) {
        return codigo.equals("000000") ? "000001" : "000000";
    }

    @Test
    void trasCincoCodigosMalos_elBuenoYaNoVale() throws Exception {
        recuperacionService.solicitarCodigo(ana.getEmail());
        String bueno = codigoDe(ana);
        for (int i = 0; i < 5; i++) {
            assertEquals(400, estado(restablecer(otroQue(bueno))));
        }
        assertEquals(400, estado(restablecer(bueno)));
        assertEquals(200, estado(login(ana.getEmail(), CLAVE)));
    }

    @Test
    void trasCuatroCodigosMalos_elBuenoVale() throws Exception {
        recuperacionService.solicitarCodigo(ana.getEmail());
        String bueno = codigoDe(ana);
        for (int i = 0; i < 4; i++) {
            assertEquals(400, estado(restablecer(otroQue(bueno))));
        }
        assertEquals(200, estado(restablecer(bueno)));
    }

    @Test
    void pedirElCodigoVariasVecesSeguidas_mandaUnCorreo_yEseCodigoSigueValiendo() throws Exception {
        recuperacionService.solicitarCodigo(ana.getEmail());
        String codigo = codigoDe(ana);
        for (int i = 0; i < 5; i++) {
            recuperacionService.solicitarCodigo(ana.getEmail());
        }
        verify(mailSender).send(any(SimpleMailMessage.class));
        assertEquals(200, estado(restablecer(codigo)));
    }

    @Test
    void pasadoUnMinuto_seMandaOtro_yComoMuchoDiezAlDia() {
        for (int i = 0; i < 15; i++) {
            recuperacionService.solicitarCodigo(ana.getEmail());
            jdbc.update("UPDATE codigo_recuperacion SET fecha_expiracion = fecha_expiracion - interval '2 minutes' "
                    + "WHERE email = ?", ana.getEmail());
        }
        assertEquals(10, jdbc.queryForObject("SELECT count(*) FROM codigo_recuperacion WHERE email = ?",
                Integer.class, ana.getEmail()));
    }

    /** El correo va en segundo plano: lo que tarda la respuesta no dice si la cuenta existe. */
    @Test
    void recuperar_noEsperaAlCorreo() throws Exception {
        org.mockito.Mockito.doAnswer(i -> {
            Thread.sleep(1500);
            return null;
        }).when(mailSender).send(any(SimpleMailMessage.class));

        long antes = System.nanoTime();
        assertEquals(200, estado(pedir(post("/api/usuarios/recuperar"), null,
                "{\"email\":\"" + ana.getEmail() + "\"}")));
        assertTrue(System.nanoTime() - antes < 1_200_000_000L);
        verify(mailSender, timeout(3000)).send(any(SimpleMailMessage.class));
    }

    // ── El login no dice qué cuentas existen ───────────────

    @Test
    void elLogin_contestaLoMismoExistaONoLaCuenta() throws Exception {
        Usuario deGoogle = crear("google");
        usuarioService.loginConGoogle(deGoogle.getEmail(), "Google");

        String malaClave = login(ana.getEmail(), "otra-cosa").getResponse().getContentAsString();
        assertEquals(malaClave, login("nadie@seguridad.test", "otra-cosa").getResponse().getContentAsString());
        assertEquals(malaClave, login(deGoogle.getEmail(), "otra-cosa").getResponse().getContentAsString());
        assertEquals(401, estado(login("nadie@seguridad.test", "otra-cosa")));
        assertEquals(401, estado(pedir(post("/api/usuarios/login"), null, "{}")));
    }

    // ── Los errores no enseñan la base de datos ────────────

    private static void sinTripas(MvcResult r) throws Exception {
        String texto = r.getResponse().getContentAsString();
        assertFalse(texto.matches("(?is).*(insert into|update usuario|constraint|\\bkey \\(|could not execute|"
                + "org\\.hibernate|java\\.lang|com\\.norday).*"), texto);
    }

    @Test
    void unCorreoOUnNombreDeUsuarioYaUsados_son409_sinEnsenarLaBaseDeDatos() throws Exception {
        Usuario bea = crear("bea");
        String token = entrar(ana);

        MvcResult correo = cambiarCorreo(ana, token, bea.getEmail(), CLAVE);
        assertEquals(409, estado(correo));
        sinTripas(correo);

        MvcResult username = pedir(put("/api/usuarios/" + ana.getUsuarioId()), token,
                "{\"username\":\"" + bea.getUsername() + "\"}");
        assertEquals(409, estado(username));
        sinTripas(username);
    }

    @Test
    void unFalloDeLaBaseDeDatos_da400ConUnTextoGenerico() throws Exception {
        MvcResult r = pedir(post("/api/habitos"), entrar(ana),
                "{\"nombre\":\"" + "x".repeat(5000) + "\",\"frecuencia\":\"DIARIO\",\"meta\":1}");
        assertEquals(400, estado(r));
        sinTripas(r);
    }

    @Test
    void unCuerpoMalEscrito_da400ConUnTextoGenerico() throws Exception {
        MvcResult r = pedir(put("/api/usuarios/" + ana.getUsuarioId()), entrar(ana), "{\"usuarioId\":\"hola\"}");
        assertEquals(400, estado(r));
        sinTripas(r);
    }

    // ── El alta y los límites ──────────────────────────────

    @Test
    void elAlta_noDejaElegirElProveedor() throws Exception {
        String unico = "eva-" + UUID.randomUUID().toString().substring(0, 8);
        assertEquals(201, estado(pedir(post("/api/usuarios/registro"), null,
                "{\"nombre\":\"Eva\",\"username\":\"" + unico + "\",\"email\":\"" + unico + "@seguridad.test\","
                        + "\"contrasena\":\"" + CLAVE + "\",\"proveedorAuth\":\"GOOGLE\"}")));
        creados.add(usuarioDAO.findByEmail(unico + "@seguridad.test").getUsuarioId());

        assertEquals(200, estado(login(unico + "@seguridad.test", CLAVE)));
    }

    @Test
    void probarLaContrasenaActual_tieneElLimiteDelLogin() throws Exception {
        String token = entrar(ana);
        String misma = ip();
        int ultimo = 0;
        for (int i = 0; i < 11; i++) {
            ultimo = mockMvc.perform(put("/api/usuarios/" + ana.getUsuarioId() + "/contrasena")
                            .header("X-Forwarded-For", misma)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"contrasenaActual\":\"otra\",\"contrasenaNueva\":\"la-nueva\"}"))
                    .andReturn().getResponse().getStatus();
        }
        assertEquals(429, ultimo);
    }

    @Test
    void guardarElPerfil_tambien_porqueDiceQueCorreosExisten() throws Exception {
        String token = entrar(ana);
        String misma = ip();
        int ultimo = 0;
        for (int i = 0; i < 11; i++) {
            ultimo = mockMvc.perform(put("/api/usuarios/" + ana.getUsuarioId())
                            .header("X-Forwarded-For", misma)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"Prueba\"}"))
                    .andReturn().getResponse().getStatus();
        }
        assertEquals(429, ultimo);
        assertEquals(200, estado(pedir(get("/api/usuarios/" + ana.getUsuarioId()), token, null)));
    }
}
