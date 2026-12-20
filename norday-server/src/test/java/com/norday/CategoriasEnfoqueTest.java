package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.CorreoBienvenidaService;
import com.norday.core.service.UsuarioService;
import com.norday.enfoque.service.RelojEnfoque;
import com.norday.gamificacion.service.MascotaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las categorías en Norday Focus (V50, D-122) de punta a punta: la sesión con
 * categoría, el cronómetro, la valoración, el resumen por categoría y los
 * datos del usuario (limpiar, exportar y juntar). Solo HTTP y SQL: así compila
 * y se ve en rojo sin el código nuevo. Sustituye a EtiquetasEnfoqueTest.
 *
 * Con @Transactional, como JuntarInvitadoTest: las sesiones de aquí no llevan
 * hábito (la de la categoría del hábito está en SesionEnfoqueTest, sin
 * transacción, porque DestinoMinutos no admite una abierta). "Ahora" es el
 * viernes 9-oct-2026 a las 10:00 de Madrid (RelojEnfoque).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CategoriasEnfoqueTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate VIERNES = LocalDate.of(2026, 10, 9);
    private static final Instant AHORA = VIERNES.atTime(10, 0).atZone(MADRID).toInstant();
    private static final String SECRETO = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP_-0123456789".substring(0, 43);

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UsuarioService usuarioService;
    @Autowired private MascotaService mascotaService;
    @Autowired private com.norday.core.service.LimpiadorCategorias limpiadorCategorias;

    @MockitoSpyBean
    private RelojEnfoque reloj;

    @MockitoBean
    private CorreoBienvenidaService correoBienvenida;

    @PersistenceContext
    private EntityManager em;

    @BeforeEach
    void ahora() {
        doReturn(AHORA).when(reloj).ahora();
    }

    // ── Datos ────────────────────────────────────────────────────

    private int usuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Categorias");
        u.setUsername("test-catf-" + System.nanoTime());
        u.setEmail("test-catf-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        mascotaService.obtenerOCrear(u.getUsuarioId());
        return u.getUsuarioId();
    }

    private String token(int usuarioId) {
        return jwtUtil.generateToken(usuarioId, "test-catf@example.com");
    }

    private JsonNode leer(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    /** Crea una categoría propia por la API y devuelve su id. */
    private int categoria(int usuarioId, String nombre) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/categorias")
                        .header("Authorization", "Bearer " + token(usuarioId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"" + nombre + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        em.flush();
        return leer(r).get("categoriaId").asInt();
    }

    private void archivar(int usuarioId, int id) throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/categorias/" + id).header("Authorization", "Bearer " + token(usuarioId)))
                .andExpect(status().isOk());
        em.flush();
    }

    private int global(String codigo) {
        return ((Number) em.createNativeQuery("SELECT categoria_id FROM categoria WHERE codigo = :c")
                .setParameter("c", codigo).getSingleResult()).intValue();
    }

    /** Una sesión de {@code minutos} que empieza {@code haceMin} minutos antes de ahora. */
    private static String sesion(String clave, int haceMin, int minutos, String estado, Integer categoria,
                                 Integer habito) {
        Instant inicio = AHORA.minusSeconds(haceMin * 60L);
        String destino = habito == null ? "null" : "{\"tipo\":\"habito\",\"id\":" + habito + "}";
        String deCategoria = categoria == null ? "" : ",\"categoria\":" + categoria;
        int objetivo = Math.max(10, ((minutos + 4) / 5) * 5);
        return "{\"clave\":\"" + clave + "\",\"inicioUtc\":\"" + inicio + "\",\"duracionSeg\":" + minutos * 60
                + ",\"duracionObjetivoMin\":" + objetivo + ",\"estado\":\"" + estado + "\",\"destino\":" + destino
                + deCategoria + "}";
    }

    /** Un cronómetro de {@code minutos}; {@code objetivo} null no lo manda. */
    private static String cronometro(String clave, int haceMin, int minutos, String estado, Integer objetivo) {
        Instant inicio = AHORA.minusSeconds(haceMin * 60L);
        return "{\"clave\":\"" + clave + "\",\"inicioUtc\":\"" + inicio + "\",\"duracionSeg\":" + minutos * 60
                + (objetivo == null ? "" : ",\"duracionObjetivoMin\":" + objetivo)
                + ",\"estado\":\"" + estado + "\",\"destino\":null,\"modo\":\"CRONOMETRO\"}";
    }

    private ResultActions enviar(int usuarioId, String cuerpo) throws Exception {
        return mockMvc.perform(post("/api/enfoque/sesiones")
                .header("Authorization", "Bearer " + token(usuarioId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private ResultActions valorar(int usuarioId, String clave, String cuerpo) throws Exception {
        return mockMvc.perform(put("/api/enfoque/sesiones/" + clave + "/valoracion")
                .header("Authorization", "Bearer " + token(usuarioId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private long numero(String sql, Object... pares) {
        em.flush();
        var q = em.createNativeQuery(sql);
        for (int k = 0; k < pares.length; k += 2) {
            q.setParameter((String) pares[k], pares[k + 1]);
        }
        Object r = q.getSingleResult();
        return r == null ? 0 : ((Number) r).longValue();
    }

    /** La categoria_ref de la sesión con esa clave; 0 si no lleva. */
    private long categoriaDeLaSesion(String clave) {
        return numero("SELECT COALESCE(categoria_ref, 0) FROM sesion_enfoque WHERE clave = CAST(:c AS UUID)",
                "c", clave);
    }

    private boolean tieneLogro(int usuarioId, String codigo) {
        return numero("SELECT count(*) FROM usuario_logro ul JOIN logro l ON l.logro_id = ul.logro_id "
                + "WHERE ul.usuario_id = :u AND l.codigo = :c", "u", usuarioId, "c", codigo) > 0;
    }

    // ── La sesión con categoría ──────────────────────────────────

    @Test
    void unaSesionConCategoria_laGuarda_yLaDevuelve_tambienEnElHistorial() throws Exception {
        int u = usuario();
        int estudio = categoria(u, "Estudio de piano");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.categoria.categoriaId").value(estudio))
                .andExpect(jsonPath("$.sesion.categoria.nombre").value("Estudio de piano"))
                .andExpect(jsonPath("$.sesion.categoria.codigo").value(nullValue()))
                .andExpect(jsonPath("$.sesion.categoria.archivada").value(false))
                .andExpect(jsonPath("$.sesion.modo").value("CUENTA_ATRAS"))
                .andExpect(jsonPath("$.sesion.valoracion").value(nullValue()))
                .andExpect(jsonPath("$.sesion.destino").value(nullValue()));
        assertEquals(estudio, categoriaDeLaSesion(clave));

        // Una de serie también vale, con su código para traducirla.
        int salud = global("CAT_SALUD");
        enviar(u, sesion(UUID.randomUUID().toString(), 90, 25, "COMPLETADA", salud, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.categoria.codigo").value("CAT_SALUD"));

        // Sin categoría: null.
        enviar(u, sesion(UUID.randomUUID().toString(), 140, 25, "COMPLETADA", null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.categoria").value(nullValue()));

        mockMvc.perform(get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sesiones[0].categoria.nombre").value("Estudio de piano"))
                .andExpect(jsonPath("$.sesiones[2].categoria").value(nullValue()));

        // Archivada, la sesión la conserva (y su nombre en el historial).
        archivar(u, estudio);
        em.clear();
        mockMvc.perform(get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(u)))
                .andExpect(jsonPath("$.sesiones[0].categoria.nombre").value("Estudio de piano"))
                .andExpect(jsonPath("$.sesiones[0].categoria.archivada").value(true));
    }

    @Test
    void conCategoriaYHabitoALaVez_400_yNoGuardaNada() throws Exception {
        int u = usuario();
        int estudio = categoria(u, "Repaso");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, 99))
                .andExpect(status().isBadRequest());
        assertEquals(0, numero("SELECT count(*) FROM sesion_enfoque WHERE clave = CAST(:c AS UUID)", "c", clave));
    }

    @Test
    void conUnaCategoriaDeOtro_oArchivada_seGuardaSinCategoria_yElReintentoEsElMismo() throws Exception {
        int u = usuario();
        int otro = usuario();
        int ajena = categoria(otro, "Ajena");
        int vieja = categoria(u, "Vieja");
        archivar(u, vieja);

        for (int pedida : new int[] {ajena, vieja, 999999}) {
            String clave = UUID.randomUUID().toString();
            int hace = pedida == ajena ? 40 : pedida == vieja ? 90 : 140;
            enviar(u, sesion(clave, hace, 25, "COMPLETADA", pedida, null))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.sesion.categoria").value(nullValue()));
            assertEquals(0, categoriaDeLaSesion(clave));
            enviar(u, sesion(clave, hace, 25, "COMPLETADA", pedida, null))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void laIdempotencia_conLaMismaCategoria200_conOtra409_yArchivadaDespuesSigue200() throws Exception {
        int u = usuario();
        int estudio = categoria(u, "Repaso");
        int trabajo = categoria(u, "Trabajo de fin");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isCreated());
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isOk());
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", trabajo, null)).andExpect(status().isConflict());
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", null, null)).andExpect(status().isConflict());
        archivar(u, estudio);
        em.clear();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isOk());
    }

    @Test
    void elResumen_porCategoria_conUnaArchivada_ySinContarLasPerdidas() throws Exception {
        int u = usuario();
        int estudio = categoria(u, "Repaso");
        int salud = global("CAT_SALUD");
        enviar(u, sesion(UUID.randomUUID().toString(), 40, 25, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 90, 30, "COMPLETADA", salud, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 140, 15, "TERMINADA", estudio, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 200, 20, "COMPLETADA", null, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 260, 5, "PERDIDA", estudio, null))
                .andExpect(status().isCreated());
        archivar(u, estudio);
        em.clear();

        mockMvc.perform(get("/api/enfoque/resumen").param("desde", VIERNES.toString())
                        .param("hasta", VIERNES.toString()).header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categorias", hasSize(2)))
                .andExpect(jsonPath("$.categorias[0].categoriaId").value(estudio))
                .andExpect(jsonPath("$.categorias[0].minutos").value(40))
                .andExpect(jsonPath("$.categorias[0].sesiones").value(2))
                .andExpect(jsonPath("$.categorias[0].archivada").value(true))
                .andExpect(jsonPath("$.categorias[1].codigo").value("CAT_SALUD"))
                .andExpect(jsonPath("$.categorias[1].minutos").value(30))
                .andExpect(jsonPath("$.sinCategoria.minutos").value(20))
                .andExpect(jsonPath("$.sinCategoria.sesiones").value(1));
    }

    // ── El cronómetro (D-122) ────────────────────────────────────

    @Test
    void elCronometro_sinObjetivoGuarda120_yPararloEsCompletarlo() throws Exception {
        int u = usuario();
        String clave = UUID.randomUUID().toString();
        enviar(u, cronometro(clave, 40, 30, "TERMINADA", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.modo").value("CRONOMETRO"))
                .andExpect(jsonPath("$.sesion.duracionObjetivoMin").value(120))
                .andExpect(jsonPath("$.sesion.estado").value("COMPLETADA"))
                // 30 minutos y el remate de completar.
                .andExpect(jsonPath("$.premio.monedas").value(35));
        // El reintento, igual, también con el objetivo explícito.
        enviar(u, cronometro(clave, 40, 30, "TERMINADA", null)).andExpect(status().isOk());
        enviar(u, cronometro(clave, 40, 30, "TERMINADA", 120)).andExpect(status().isOk());
        // La misma clave como cuenta atrás no es la misma sesión.
        enviar(u, sesion(clave, 40, 30, "COMPLETADA", null, null)).andExpect(status().isConflict());
    }

    @Test
    void elCronometro_conOtroObjetivo_oUnModoQueNoExiste_400() throws Exception {
        int u = usuario();
        enviar(u, cronometro(UUID.randomUUID().toString(), 40, 30, "COMPLETADA", 60))
                .andExpect(status().isBadRequest());
        String raro = sesion(UUID.randomUUID().toString(), 40, 25, "COMPLETADA", null, null)
                .replace("}", ",\"modo\":\"AL_REVES\"}");
        enviar(u, raro).andExpect(status().isBadRequest());
    }

    @Test
    void losLogrosDeSesionLarga_enElCronometro_mirandLosMinutosReales() throws Exception {
        int u = usuario();
        enviar(u, cronometro(UUID.randomUUID().toString(), 40, 30, "TERMINADA", null))
                .andExpect(status().isCreated());
        assertFalse(tieneLogro(u, "ENFOQUE_SESION_60"), "30 minutos no son una sesión de una hora");
        assertFalse(tieneLogro(u, "ENFOQUE_SESION_120"));

        enviar(u, cronometro(UUID.randomUUID().toString(), 140, 65, "TERMINADA", null))
                .andExpect(status().isCreated());
        assertTrue(tieneLogro(u, "ENFOQUE_SESION_60"));
        assertFalse(tieneLogro(u, "ENFOQUE_SESION_120"));
    }

    // ── La valoración (D-122) ────────────────────────────────────

    @Test
    void valorar_guardaYSustituye_yUnNullLoQuita() throws Exception {
        int u = usuario();
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", null, null)).andExpect(status().isCreated());

        valorar(u, clave, "{\"valoracion\":4,\"nota\":\"  Muy centrado  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valoracion").value(4))
                .andExpect(jsonPath("$.nota").value("Muy centrado"));
        assertEquals(4, numero("SELECT valoracion FROM sesion_enfoque WHERE clave = CAST(:c AS UUID)", "c", clave));

        valorar(u, clave, "{\"valoracion\":2,\"nota\":\"   \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valoracion").value(2))
                .andExpect(jsonPath("$.nota").value(nullValue()));
        valorar(u, clave, "{\"valoracion\":null,\"nota\":null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valoracion").value(nullValue()));

        mockMvc.perform(get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(u)))
                .andExpect(jsonPath("$.sesiones[0].valoracion").value(nullValue()));
    }

    @Test
    void valorar_fueraDeRango_400_unaNotaLarga_400_yLaDeOtro_404() throws Exception {
        int u = usuario();
        int otro = usuario();
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", null, null)).andExpect(status().isCreated());

        valorar(u, clave, "{\"valoracion\":6}").andExpect(status().isBadRequest());
        valorar(u, clave, "{\"valoracion\":0}").andExpect(status().isBadRequest());
        valorar(u, clave, "{\"nota\":\"" + "a".repeat(501) + "\"}").andExpect(status().isBadRequest());
        valorar(u, clave, "{\"nota\":\"" + "a".repeat(500) + "\"}").andExpect(status().isOk());
        valorar(otro, clave, "{\"valoracion\":3}").andExpect(status().isNotFound());
        valorar(u, UUID.randomUUID().toString(), "{\"valoracion\":3}").andExpect(status().isNotFound());
    }

    // ── Lo ganado, en el historial (Quim, 18-dic) ────────────────

    @Test
    void elHistorial_llevaLoGanado_lasMonedasLaXpYLosLogrosDeLaSesion_yDelAporte() throws Exception {
        int u = usuario();
        String clave = UUID.randomUUID().toString();
        JsonNode alta = leer(enviar(u, sesion(clave, 40, 25, "COMPLETADA", null, null))
                .andExpect(status().isCreated()).andReturn());
        JsonNode premio = alta.get("premio");
        assertTrue(premio.get("monedas").asInt() > 0, "una sesión de 25 min paga monedas");
        assertEquals(premio.get("monedas").asInt(), numero(
                "SELECT premio_monedas FROM sesion_enfoque WHERE clave = CAST(:c AS UUID)", "c", clave));
        // El premio se escribe por SQL: la sesión de Hibernate del test no lo ve.
        em.clear();

        JsonNode fila = leer(mockMvc.perform(get("/api/enfoque/sesiones")
                        .header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk()).andReturn()).get("sesiones").get(0);
        assertEquals(clave, fila.get("clave").asText());
        assertEquals(premio.get("monedas").asInt(), fila.get("premio").get("monedas").asInt());
        assertEquals(premio.get("xp").asInt(), fila.get("premio").get("xp").asInt());
        assertEquals(premio.get("logros"), fila.get("premio").get("logros"), "los mismos logros, como lista");
        assertEquals(premio.get("topeAlcanzado").asBoolean(), fila.get("premio").get("topeAlcanzado").asBoolean());
        // Sin hábito, el aporte no paga nada, pero lleva sus campos.
        assertEquals(0, fila.get("aporte").get("monedas").asInt());
        assertEquals(0, fila.get("aporte").get("xp").asInt());
        assertTrue(fila.get("aporte").get("logros").isArray());
    }

    // ── El historial: sin perdidas y con filtro (Quim, 18-dic) ───

    private JsonNode historial(int usuarioId, String categoria) throws Exception {
        var peticion = get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(usuarioId));
        if (categoria != null) {
            peticion = peticion.param("categoria", categoria);
        }
        return leer(mockMvc.perform(peticion).andExpect(status().isOk()).andReturn());
    }

    private List<String> claves(JsonNode respuesta) {
        List<String> claves = new ArrayList<>();
        respuesta.get("sesiones").forEach(s -> claves.add(s.get("clave").asText()));
        return claves;
    }

    @Test
    void elHistorial_sinPerdidas_conFiltroPorCategoria_yLaListaDeLasQueTienenSesiones() throws Exception {
        int u = usuario();
        int piano = categoria(u, "Piano");
        int soloPerdida = categoria(u, "Solo perdidas");
        int salud = global("CAT_SALUD");
        String conPiano = UUID.randomUUID().toString();
        String conSalud = UUID.randomUUID().toString();
        String sinNada = UUID.randomUUID().toString();
        String perdida = UUID.randomUUID().toString();
        enviar(u, sesion(conPiano, 40, 25, "COMPLETADA", piano, null)).andExpect(status().isCreated());
        enviar(u, sesion(conSalud, 90, 25, "COMPLETADA", salud, null)).andExpect(status().isCreated());
        enviar(u, sesion(sinNada, 140, 15, "TERMINADA", null, null)).andExpect(status().isCreated());
        enviar(u, sesion(perdida, 200, 5, "PERDIDA", soloPerdida, null)).andExpect(status().isCreated());
        em.clear();

        JsonNode todas = historial(u, null);
        assertEquals(List.of(conPiano, conSalud, sinNada), claves(todas), "las perdidas no salen");
        assertEquals(3, todas.get("total").asInt());
        List<Integer> ids = new ArrayList<>();
        todas.get("categorias").forEach(c -> ids.add(c.get("categoriaId").asInt()));
        assertEquals(2, ids.size(), "solo las que tienen sesiones que salen: " + ids);
        assertTrue(ids.containsAll(List.of(piano, salud)));
        assertFalse(ids.contains(soloPerdida), "una categoría con solo perdidas no sale");
        assertTrue(todas.get("conSinCategoria").asBoolean());

        JsonNode dePiano = historial(u, String.valueOf(piano));
        assertEquals(List.of(conPiano), claves(dePiano));
        assertEquals(1, dePiano.get("total").asInt());
        assertEquals(2, dePiano.get("categorias").size(), "la lista del filtro no se filtra");

        assertEquals(List.of(sinNada), claves(historial(u, "0")), "0: sin categoría");
        assertEquals(List.of(), claves(historial(u, String.valueOf(soloPerdida))));
        mockMvc.perform(get("/api/enfoque/sesiones").param("categoria", "-3")
                        .header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isBadRequest());
    }

    // ── Cambiar la categoría (D-125, F15) ────────────────────────

    private ResultActions cambiarCategoria(int usuarioId, String clave, String cuerpo) throws Exception {
        var peticion = put("/api/enfoque/sesiones/" + clave + "/categoria")
                .header("Authorization", "Bearer " + token(usuarioId))
                .contentType(MediaType.APPLICATION_JSON);
        return mockMvc.perform(cuerpo == null ? peticion : peticion.content(cuerpo));
    }

    @Test
    void cambiarCategoria_aUnaPropia_aUnaGlobal_yANull_laGuarda_yElResumenLaSigue() throws Exception {
        int u = usuario();
        int piano = categoria(u, "Piano");
        int salud = global("CAT_SALUD");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", null, null)).andExpect(status().isCreated());

        cambiarCategoria(u, clave, "{\"categoriaId\":" + piano + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clave").value(clave))
                // La forma de una fila del historial: la app sustituye la fila
                // por esta respuesta y no debe perder lo ganado.
                .andExpect(jsonPath("$.premio.monedas").isNumber())
                .andExpect(jsonPath("$.aporte.estado").value("SIN_DESTINO"))
                .andExpect(jsonPath("$.categoria.categoriaId").value(piano))
                .andExpect(jsonPath("$.categoria.nombre").value("Piano"));
        assertEquals(piano, categoriaDeLaSesion(clave));

        cambiarCategoria(u, clave, "{\"categoriaId\":" + salud + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria.codigo").value("CAT_SALUD"));
        assertEquals(salud, categoriaDeLaSesion(clave));
        em.clear();
        mockMvc.perform(get("/api/enfoque/resumen").param("desde", VIERNES.toString())
                        .param("hasta", VIERNES.toString()).header("Authorization", "Bearer " + token(u)))
                .andExpect(jsonPath("$.categorias", hasSize(1)))
                .andExpect(jsonPath("$.categorias[0].codigo").value("CAT_SALUD"))
                .andExpect(jsonPath("$.categorias[0].minutos").value(25))
                .andExpect(jsonPath("$.sinCategoria.sesiones").value(0));

        cambiarCategoria(u, clave, "{\"categoriaId\":null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria").value(nullValue()));
        assertEquals(0, categoriaDeLaSesion(clave));
        mockMvc.perform(get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(u)))
                .andExpect(jsonPath("$.sesiones[0].categoria").value(nullValue()));
    }

    @Test
    void cambiarCategoria_conHabito409_ajenaOArchivada400_deOtro404_ySinCuerpo400() throws Exception {
        int u = usuario();
        int otro = usuario();
        int propia = categoria(u, "Lectura");
        int archivada = categoria(u, "Vieja");
        archivar(u, archivada);
        int ajena = categoria(otro, "Suya");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", propia, null)).andExpect(status().isCreated());

        cambiarCategoria(u, clave, "{\"categoriaId\":" + ajena + "}").andExpect(status().isBadRequest());
        cambiarCategoria(u, clave, "{\"categoriaId\":" + archivada + "}").andExpect(status().isBadRequest());
        cambiarCategoria(u, clave, "{\"categoriaId\":999999999}").andExpect(status().isBadRequest());
        cambiarCategoria(u, clave, null).andExpect(status().isBadRequest());
        cambiarCategoria(otro, clave, "{\"categoriaId\":null}").andExpect(status().isNotFound());
        cambiarCategoria(u, UUID.randomUUID().toString(), "{\"categoriaId\":null}")
                .andExpect(status().isNotFound());
        cambiarCategoria(u, "no-es-una-clave", "{\"categoriaId\":null}").andExpect(status().isNotFound());
        assertEquals(propia, categoriaDeLaSesion(clave));

        // Una sesión que fue a un hábito: su categoría es la del hábito (el
        // alta con hábito no cabe en una transacción abierta; se marca a mano).
        String conHabito = UUID.randomUUID().toString();
        enviar(u, sesion(conHabito, 100, 25, "COMPLETADA", null, null)).andExpect(status().isCreated());
        em.createNativeQuery("UPDATE sesion_enfoque SET destino_tipo = 'habito', destino_ref = 1 "
                + "WHERE clave = CAST(:c AS UUID)").setParameter("c", conHabito).executeUpdate();
        em.flush();
        em.clear();
        cambiarCategoria(u, conHabito, "{\"categoriaId\":" + propia + "}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").isNotEmpty());
        assertEquals(0, categoriaDeLaSesion(conHabito));
    }

    // ── Los datos del usuario ────────────────────────────────────

    @Test
    void laBaja_borraLasSesionesYSusCategorias() throws Exception {
        int u = usuario();
        int estudio = categoria(u, "Repaso");
        int vieja = categoria(u, "Vieja");
        enviar(u, sesion(UUID.randomUUID().toString(), 40, 25, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 90, 25, "COMPLETADA", vieja, null))
                .andExpect(status().isCreated());
        archivar(u, vieja);

        // Como en una petición propia: sin las entidades que han dejado las de antes.
        em.flush();
        em.clear();
        usuarioService.eliminarCuenta(u);

        assertEquals(0, numero("SELECT count(*) FROM categoria WHERE creador_id = :u", "u", u));
        assertEquals(0, numero("SELECT count(*) FROM sesion_enfoque WHERE usuario_ref = :u", "u", u));
    }

    /**
     * El orden de los limpiadores no está fijado: si el de las categorías
     * corre antes que el de Focus, las sesiones sueltan la categoría
     * (OyenteCategoriasEnfoque.alBorrar) y la clave ajena deja borrarla.
     */
    @Test
    void elLimpiadorDeCategorias_soltaLasSesionesAunqueCorraAntes() throws Exception {
        int u = usuario();
        int repaso = categoria(u, "Repaso");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", repaso, null)).andExpect(status().isCreated());
        em.flush();
        em.clear();

        limpiadorCategorias.limpiar(em.find(Usuario.class, u));

        assertEquals(0, numero("SELECT count(*) FROM categoria WHERE creador_id = :u", "u", u));
        assertEquals(0, categoriaDeLaSesion(clave));
    }

    @Test
    void laExportacion_llevaCadaSesionConElNombreDeSuCategoria_suModoYSuValoracion() throws Exception {
        int u = usuario();
        int estudio = categoria(u, "Repaso");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isCreated());
        valorar(u, clave, "{\"valoracion\":5,\"nota\":\"Bien\"}").andExpect(status().isOk());
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/usuarios/" + u + "/exportar").header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enfoque.sesiones[0].categoria").value("Repaso"))
                .andExpect(jsonPath("$.enfoque.sesiones[0].modo").value("CUENTA_ATRAS"))
                .andExpect(jsonPath("$.enfoque.sesiones[0].valoracion").value(5))
                .andExpect(jsonPath("$.enfoque.sesiones[0].nota").value("Bien"));
    }

    // ── Juntar un invitado (T-213) ───────────────────────────────

    private JsonNode crearInvitado(String ip) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/usuarios/invitado")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secreto\":\"" + SECRETO + "\"}"))
                .andReturn();
        assertEquals(201, r.getResponse().getStatus());
        return leer(r);
    }

    /** Una cuenta de correo de verdad: un invitado convertido. */
    private int crearCuenta(String ip, String email) throws Exception {
        JsonNode s = crearInvitado(ip);
        int id = s.get("usuarioId").asInt();
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + id + "/convertir")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + s.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus());
        return id;
    }

    @Test
    void juntar_conElMismoNombre_lasSesionesPasanALaCategoriaDeLaCuenta() throws Exception {
        String ip = "10.21.7.1";
        String email = "catf-juntar-" + System.nanoTime() + "@example.com";
        int cuenta = crearCuenta(ip, email);
        int estudioCuenta = categoria(cuenta, "Repaso");
        JsonNode invitado = crearInvitado(ip);
        int inv = invitado.get("usuarioId").asInt();
        int estudioInvitado = categoria(inv, "repaso");
        String clave = UUID.randomUUID().toString();
        enviar(inv, sesion(clave, 40, 25, "COMPLETADA", estudioInvitado, null)).andExpect(status().isCreated());

        em.flush();
        em.clear();
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + inv + "/juntar")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + invitado.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());

        assertEquals(estudioCuenta, categoriaDeLaSesion(clave));
        assertEquals(cuenta, numero("SELECT usuario_ref FROM sesion_enfoque WHERE clave = CAST(:c AS UUID)",
                "c", clave));
    }
}
