package com.norday;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.norday.conocimiento.config.LogrosConocimientoInitializer;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO.ResumenRespuestas;
import com.norday.conocimiento.service.LogrosConocimientoService;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.service.LogroService;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.UsuarioMonedaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los logros de Norday Conocimiento contra Postgres: la siembra y sus series, el
 * premio de la primera lectura con sus monedas aparte, el reintento, las rachas
 * (una lectura que llega tarde y una salvada por el protector), qué cuenta como
 * recordado, el progreso de las series y cuántas consultas cuesta mirarlos.
 *
 * «Ahora» es el 21-nov-2026 a las 21:30Z: las 22:30 en Madrid, día 21.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LogrosConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 11, 21);

    private static final List<String> CODIGOS = List.of(
            "CONO_PRIMERA_PILDORA", "CONO_PRIMER_ACIERTO", "CONO_RACHA_3", "CONO_RACHA_7", "CONO_RACHA_30",
            "CONO_PILDORAS_10", "CONO_50_ACIERTOS", "CONO_NIVEL_COMPLETO", "CONO_TRES_RAMAS",
            "CONO_PRIMER_REPASO", "CONO_DIAS_15", "CONO_DIAS_40", "CONO_DIAS_100", "CONO_DE_VUELTA",
            "CONO_PRIMERA_A_7_DIAS", "CONO_MEMORIA_10", "CONO_MEMORIA_25", "CONO_MEMORIA_40", "CONO_DEL_FALLO",
            "CONO_150_ACIERTOS", "CONO_300_ACIERTOS", "CONO_PILDORAS_20", "CONO_PILDORAS_30",
            "CONO_RUTAS_1", "CONO_RUTAS_3", "CONO_RELECTURA");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private ILogroDAO logroDAO;
    @Autowired private LogrosConocimientoInitializer initializer;
    @Autowired private UsuarioMonedaService usuarioMonedaService;
    @Autowired private MascotaService mascotaService;
    @Autowired private LogroService logroService;
    @Autowired private LogrosConocimientoService logrosConocimientoService;
    @Autowired private IRespuestaRetoDAO respuestaDAO;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
        // Con los retos encendidos, sus logros vuelven a estar activos.
        doReturn(true).when(retos).activos();
        initializer.run();
        usuario = nuevoUsuario();
        String sufijo = String.valueOf(System.nanoTime());
        Categoria rama = new Categoria("RAMA_LOG_" + sufijo, "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-log-" + sufijo, rama, "Ruta de prueba", null, 1);
        em.persist(ruta);
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        em.flush();
        em.clear();
    }

    // --- La siembra ---

    @Test
    void todosExistenAlArrancarYSonDeConocimiento_2600MonedasEnTotal() {
        int total = 0;
        for (String codigo : CODIGOS) {
            Logro logro = logroDAO.findByCodigo(codigo);
            assertNotNull(logro, "falta " + codigo);
            assertEquals("conocimiento", logro.getOrigenApp(), codigo);
            total += logro.getPuntos();
        }
        assertEquals(26, CODIGOS.size());
        assertEquals(2600, total, "lo mismo que reparte Norday Focus");
    }

    @Test
    void lasSeriesConSuMedallaYLosSueltosSinElla() {
        serie("CONO_MEMORIA_10", "CONO_MEMORIA", 10, "BRONCE");
        serie("CONO_150_ACIERTOS", "CONO_ACIERTOS", 150, "PLATA");
        serie("CONO_RACHA_30", "CONO_RACHA", 30, "ORO");
        serie("CONO_DIAS_100", "CONO_DIAS", 100, "ORO");
        serie("CONO_PILDORAS_20", "CONO_PILDORAS", 20, "PLATA");
        serie("CONO_RUTAS_1", "CONO_RUTAS", 1, "BRONCE");
        serie("CONO_PRIMERA_PILDORA", null, null, null);
        serie("CONO_NIVEL_COMPLETO", null, null, null);
    }

    @Test
    void losQueYaExistianSueltos_recibenSuSerieAlArrancar_ySoloEso() {
        Logro logro = logroDAO.findByCodigo("CONO_50_ACIERTOS");
        logro.setSerie(null);
        logro.setEscalon(null);
        logro.setMedalla(null);
        logro.setNombre("Nombre de antes");
        logroDAO.update(logro);
        em.flush();
        em.clear();

        initializer.run();
        em.flush();
        em.clear();

        serie("CONO_50_ACIERTOS", "CONO_ACIERTOS", 50, "BRONCE");
        assertEquals("Nombre de antes", logroDAO.findByCodigo("CONO_50_ACIERTOS").getNombre());
    }

    private void serie(String codigo, String serie, Integer escalon, String medalla) {
        Logro logro = logroDAO.findByCodigo(codigo);
        assertEquals(serie, logro.getSerie(), codigo);
        assertEquals(escalon, logro.getEscalon(), codigo);
        assertEquals(medalla, logro.getMedalla(), codigo);
    }

    @Test
    void volverAEjecutarElInitializerNoCreaMas() {
        long antes = logrosDeConocimiento();
        initializer.run();
        em.flush();
        assertEquals(26, antes);
        assertEquals(antes, logrosDeConocimiento());
    }

    @Test
    void elCatalogoDeHabitosNoLosTieneYElDeConocimientoSi() throws Exception {
        JsonNode habitos = catalogo("habitos");
        JsonNode conocimiento = catalogo("conocimiento");
        for (String codigo : CODIGOS) {
            assertFalse(enCatalogo(habitos, codigo), "habitos no debe ver " + codigo);
            assertTrue(enCatalogo(conocimiento, codigo), "conocimiento debe ver " + codigo);
        }
    }

    // --- El premio de la primera lectura ---

    @Test
    void laPrimeraLecturaTraeElLogroConSusMonedasAparte() throws Exception {
        Pildora p = pildoraConRetos();
        int saldoAntes = saldo();
        em.flush();
        em.clear();

        enviar(UUID.randomUUID().toString(), p, "2026-11-21T21:29:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(5))
                .andExpect(jsonPath("$.premio.logros.length()").value(1))
                .andExpect(jsonPath("$.premio.logros[0]").value("CONO_PRIMERA_PILDORA"));
        em.flush();
        em.clear();

        assertEquals(saldoAntes + 5 + 50, saldo());
    }

    @Test
    void elReintentoConLaMismaClaveDevuelveLoMismoYNoPagaOtraVez() throws Exception {
        Pildora p = pildoraConRetos();
        String clave = UUID.randomUUID().toString();
        em.flush();
        em.clear();

        MvcResult primero = enviar(clave, p, "2026-11-21T21:29:00Z").andExpect(status().isCreated()).andReturn();
        em.flush();
        em.clear();
        int saldoTras = saldo();
        MvcResult segundo = enviar(clave, p, "2026-11-21T21:29:00Z").andExpect(status().isOk()).andReturn();
        em.flush();
        em.clear();

        assertEquals(primero.getResponse().getContentAsString(), segundo.getResponse().getContentAsString());
        assertEquals(saldoTras, saldo());
        assertEquals(1, em.createQuery("SELECT COUNT(ul) FROM UsuarioLogro ul WHERE ul.usuario.usuarioId = :u "
                        + "AND ul.logro.codigo = 'CONO_PRIMERA_PILDORA'", Long.class)
                .setParameter("u", usuario.getUsuarioId()).getSingleResult());
    }

    // --- Rachas ---

    @Test
    void unaLecturaDeAnteayerQueLlegaHoyConAyerYHoyHechosDaLaRachaDeTres() throws Exception {
        Pildora hoy = pildoraConRetos();
        Pildora ayer = pildoraConRetos();
        Pildora anteayer = pildoraConRetos();
        em.flush();
        em.clear();

        enviar(UUID.randomUUID().toString(), hoy, "2026-11-21T20:00:00Z").andExpect(status().isCreated());
        em.flush();
        em.clear();
        enviar(UUID.randomUUID().toString(), ayer, "2026-11-20T12:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.logros").isEmpty());
        em.flush();
        em.clear();

        enviar(UUID.randomUUID().toString(), anteayer, "2026-11-19T12:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.logros[0]").value("CONO_RACHA_3"));
    }

    @Test
    void conUnHuecoSalvadoPorElProtectorLaLecturaDeHoyDaLaRachaDeSiete() throws Exception {
        Pildora vieja = pildora();
        Pildora lectura = pildoraConRetos();
        // Los días −8 a −6 y −4 a −1; el −5 queda vacío y lo salva el protector.
        // Van directas a la base: la app no deja enviar una lectura de hace más de 7 días.
        for (int atras : new int[]{8, 7, 6, 4, 3, 2, 1}) {
            LocalDate dia = HOY.minusDays(atras);
            em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), vieja,
                    UUID.randomUUID(), dia, dia.atTime(12, 0)));
        }
        em.flush();
        em.clear();

        MvcResult resultado = enviar(UUID.randomUUID().toString(), lectura, "2026-11-21T20:00:00Z")
                .andExpect(status().isCreated()).andReturn();

        List<String> logros = new java.util.ArrayList<>();
        json.readTree(resultado.getResponse().getContentAsString()).path("premio").path("logros")
                .forEach(l -> logros.add(l.asText()));
        assertTrue(logros.contains("CONO_RACHA_3"), logros.toString());
        assertTrue(logros.contains("CONO_RACHA_7"), logros.toString());
        assertFalse(logros.contains("CONO_RACHA_30"), logros.toString());
    }

    // --- Qué cuenta como recordado ---

    @Test
    void recordado_esAcertarloTrasSieteDiasSinVerlo() {
        Pildora p = pildoraConRetos();
        lectura(p, 20);
        Reto a = retoDe(p, "a");
        respuesta(a, 14, true);   // 6 días: aún no
        esperar(1, 1, 0, 0, 0);
        respuesta(a, 7, true);    // 7 días: recordado, pero no a la primera
        esperar(2, 2, 0, 1, 0);
        respuesta(a, 0, true);    // el mismo reto otra vez no suma
        esperar(3, 3, 0, 1, 0);
    }

    @Test
    void aLaPrimera_soloSiEsLaPrimeraVezQueLoContesta() {
        Pildora p = pildoraConRetos();
        lectura(p, 20);
        respuesta(retoDe(p, "a"), 13, true);
        esperar(1, 1, 0, 1, 1);
        respuesta(retoDe(p, "b"), 13, false);
        respuesta(retoDe(p, "b"), 5, true);
        esperar(2, 2, 1, 2, 1);
    }

    @Test
    void releerLaPildoraEntreMedias_noEsRecordar() {
        Pildora p = pildoraConRetos();
        lectura(p, 20);
        lectura(p, 3);
        respuesta(retoDe(p, "a"), 1, true);
        esperar(1, 1, 0, 0, 0);
    }

    @Test
    void elInmediato_cuentaComoAciertoPeroNoComoRepasoNiRecordado() {
        Pildora p = pildoraConRetos();
        lectura(p, 20);
        respuesta(retoDe(p, "inm"), 5, true);
        esperar(1, 0, 0, 0, 0);
    }

    @Test
    void lasRespuestasDeOtroUsuario_noCuentan() {
        Pildora p = pildoraConRetos();
        lectura(p, 20);
        respuesta(retoDe(p, "a"), 5, true);
        usuario = nuevoUsuario();
        em.flush();
        esperar(0, 0, 0, 0, 0);
    }

    // --- De punta a punta ---

    @Test
    void acertarDeLaBandejaUnRetoDeHaceOchoDias_daLosDeMemoria() throws Exception {
        Pildora p = pildoraConRetos();
        lectura(p, 8);
        Reto a = retoDe(p, "a");
        em.persist(new UsuarioReto(em.find(Usuario.class, usuario.getUsuarioId()), a,
                HOY.minusDays(1).atTime(0, 0)));
        em.flush();
        em.clear();

        JsonNode logros = responder(a).path("premio").path("logros");

        List<String> codigos = new java.util.ArrayList<>();
        logros.forEach(l -> codigos.add(l.asText()));
        assertEquals(List.of("CONO_PRIMERA_PILDORA", "CONO_PRIMER_ACIERTO", "CONO_PRIMER_REPASO",
                "CONO_PRIMERA_A_7_DIAS", "CONO_DE_VUELTA"), codigos, "en el orden en que se dan");
    }

    @Test
    void releerlaOtroDia_daRelectura_yElMismoDiaNo() throws Exception {
        Pildora p = pildoraConRetos();
        lectura(p, 1);
        em.flush();
        em.clear();
        String hoy = enviar(UUID.randomUUID().toString(), p, "2026-11-21T20:00:00Z")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertTrue(hoy.contains("CONO_RELECTURA"), hoy);

        usuario = nuevoUsuario();
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        enviar(UUID.randomUUID().toString(), p, "2026-11-21T19:00:00Z").andExpect(status().isCreated());
        String otra = enviar(UUID.randomUUID().toString(), p, "2026-11-21T20:00:00Z")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertFalse(otra.contains("CONO_RELECTURA"), otra);
    }

    // --- El progreso de las series ---

    @Test
    void elProgresoTraeLasSeisSeries_conLasMismasCuentasQueAlOtorgar() throws Exception {
        em.createNativeQuery("INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso) "
                        + "VALUES (?1, 'conocimiento', ?2, ?2) ON CONFLICT DO NOTHING")
                .setParameter(1, usuario.getUsuarioId()).setParameter(2, HOY).executeUpdate();
        for (int i = 0; i < 5; i++) {
            Pildora p = pildoraConRetos();
            lectura(p, 12);
            respuesta(retoDe(p, "inm"), 12, true);
            respuesta(retoDe(p, "a"), 2, true);
        }
        em.flush();
        em.clear();
        logrosConocimientoService.evaluar(em.find(Usuario.class, usuario.getUsuarioId()), Set.of());
        em.flush();
        em.clear();

        JsonNode series = json.readTree(mockMvc.perform(
                        get("/api/gamificacion/logros/progreso/" + usuario.getUsuarioId())
                                // Sin ella, UsoAppFilter lo apunta en habitos y salen también sus series.
                                .header("X-Norday-App", "conocimiento")
                                .header("Authorization", token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        List<String> resumen = new java.util.ArrayList<>();
        for (JsonNode s : series) {
            resumen.add(s.get("serie").asText() + " " + s.get("valor").asInt() + " "
                    + (s.get("medalla").isNull() ? null : s.get("medalla").asText()) + " " + s.get("siguiente").get("faltan").asInt());
        }
        // Hace 12 y hace 2 días: sin racha hoy, dos días, una ruta entera de cinco.
        assertEquals(List.of("CONO_MEMORIA 5 null 5", "CONO_ACIERTOS 10 null 40", "CONO_RACHA 0 null 3",
                "CONO_DIAS 2 null 13", "CONO_PILDORAS 5 null 5", "CONO_RUTAS 1 BRONCE 2"), resumen);
        assertTrue(logroService.codigosDeUsuario(usuario.getUsuarioId()).contains("CONO_NIVEL_COMPLETO"));
    }

    // --- Cuántas consultas cuesta ---

    @Test
    void mirarlosCuestaNueveConsultasComoMucho_yNingunaAQuienLosTieneTodos() {
        Pildora p = pildora();
        lectura(p, 0);
        em.flush();
        Usuario u = em.find(Usuario.class, usuario.getUsuarioId());
        logrosConocimientoService.evaluar(u, Set.of());
        em.flush();
        Set<String> tiene = Set.copyOf(logroService.codigosDeUsuario(u.getUsuarioId()));
        assertEquals(Set.of("CONO_PRIMERA_PILDORA"), tiene);

        assertEquals(9, consultas(() -> logrosConocimientoService.evaluar(u, tiene)));
        assertEquals(0, consultas(() -> logrosConocimientoService.evaluar(u, Set.copyOf(CODIGOS))));
    }

    private long consultas(Runnable accion) {
        Statistics cuenta = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        boolean antes = cuenta.isStatisticsEnabled();
        cuenta.setStatisticsEnabled(true);
        try {
            long inicio = cuenta.getPrepareStatementCount();
            accion.run();
            return cuenta.getPrepareStatementCount() - inicio;
        } finally {
            cuenta.setStatisticsEnabled(antes);
        }
    }

    // --- datos ---

    private JsonNode catalogo(String appId) throws Exception {
        String respuesta = mockMvc.perform(get("/api/gamificacion/logros/catalogo")
                        .header("X-Norday-App", appId)
                        .header("Authorization", token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta);
    }

    private static boolean enCatalogo(JsonNode catalogo, String codigo) {
        for (JsonNode logro : catalogo) {
            if (codigo.equals(logro.path("codigo").asText())) return true;
        }
        return false;
    }

    private long logrosDeConocimiento() {
        return em.createQuery("SELECT COUNT(l) FROM Logro l WHERE l.origenApp = 'conocimiento' AND l.codigo LIKE 'CONO%'",
                Long.class).getSingleResult();
    }

    private ResultActions enviar(String clave, Pildora p, String leidaUtc) throws Exception {
        return mockMvc.perform(post("/api/conocimiento/lecturas")
                .header("Authorization", token())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"clave\":\"" + clave + "\",\"pildoraId\":" + p.getPildoraId()
                        + ",\"leidaUtc\":\"" + leidaUtc + "\"}"));
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
    }

    private int saldo() {
        return usuarioMonedaService.consultarSaldo(usuario.getUsuarioId());
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Logros Conocimiento");
        u.setUsername("test-logcono-" + System.nanoTime());
        u.setEmail("test-logcono-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private Pildora pildora() {
        contador++;
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
        p.setCodigo("pildora-log-" + System.nanoTime() + "-" + contador);
        p.setTemario(ruta);
        p.setNivel(1);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    /** Con tres retos: uno inmediato y dos que no (así no queda «hecha» al leerla). */
    private Pildora pildoraConRetos() {
        Pildora p = pildora();
        reto(p, "inm", true);
        reto(p, "a", false);
        reto(p, "b", false);
        return p;
    }

    private Reto retoDe(Pildora p, String marca) {
        return em.createQuery("SELECT r FROM Reto r WHERE r.codigo = :codigo", Reto.class)
                .setParameter("codigo", p.getCodigo() + "-" + marca).getSingleResult();
    }

    /** Una lectura de hace {@code atras} días, a las 8:00 UTC, directa a la base. */
    private void lectura(Pildora p, int atras) {
        LocalDate dia = HOY.minusDays(atras);
        em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), p, UUID.randomUUID(), dia,
                dia.atTime(8, 0)));
    }

    /** Una respuesta de hace {@code atras} días, a las 9:00 UTC, directa a la base. */
    private void respuesta(Reto reto, int atras, boolean acierto) {
        LocalDate dia = HOY.minusDays(atras);
        em.persist(new RespuestaReto(em.find(Usuario.class, usuario.getUsuarioId()), reto, UUID.randomUUID(),
                acierto ? 1 : 0, acierto, dia, dia.atTime(9, 0)));
    }

    private void esperar(long aciertos, long repasos, long delFallo, long recordados, long aLaPrimera) {
        em.flush();
        assertEquals(new ResumenRespuestas(aciertos, repasos, delFallo, recordados, aLaPrimera),
                respuestaDAO.resumenParaLogros(usuario.getUsuarioId(), 7));
    }

    private JsonNode responder(Reto reto) throws Exception {
        return json.readTree(mockMvc.perform(post("/api/conocimiento/retos/" + reto.getRetoId() + "/respuestas")
                        .header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"opcion\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private void reto(Pildora p, String marca, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
    }
}
