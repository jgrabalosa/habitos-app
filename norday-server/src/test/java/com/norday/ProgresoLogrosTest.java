package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.enfoque.model.EstadoAporte;
import com.norday.enfoque.model.EstadoSesion;
import com.norday.enfoque.model.SesionEnfoque;
import com.norday.enfoque.service.LogrosEnfoqueService;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.model.UsuarioLogro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.habitos.model.Categoria;
import com.norday.habitos.model.Frecuencia;
import com.norday.habitos.model.Habito;
import com.norday.habitos.model.Registro;
import com.norday.habitos.service.LogrosHabitosService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-121c: el progreso de cada serie de logros, contra Postgres de verdad.
 * Cada test que mira un valor lo compara también con lo que otorgan los logros
 * (mismas cuentas compartidas). El @Transactional deshace todo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProgresoLogrosTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 1, 1);
    private static final LocalDate DIA = LocalDate.of(2026, 12, 4);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private ILogroDAO logroDAO;
    @Autowired private LogrosHabitosService logrosHabitosService;
    @Autowired private LogrosEnfoqueService logrosEnfoqueService;

    @PersistenceContext
    private EntityManager em;

    private int sesiones = 0;

    // ── Datos ───────────────────────────────────────────────

    private Usuario usuario(String... apps) {
        Usuario u = new Usuario();
        u.setNombre("Test Progreso");
        u.setUsername("test-progreso-" + System.nanoTime());
        u.setEmail("test-progreso-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        // Directo a la tabla y no con UsoAppService.anotar: su caché en memoria (usuario:app → día)
        // sobrevive a los contextos cacheados de la suite, y con ids repetidos se salta la escritura.
        for (String app : apps) {
            em.createNativeQuery("INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso) "
                            + "VALUES (:usuario, :app, :dia, :dia) ON CONFLICT DO NOTHING")
                    .setParameter("usuario", u.getUsuarioId())
                    .setParameter("app", app)
                    .setParameter("dia", DIA)
                    .executeUpdate();
        }
        return u;
    }

    private Habito habito(Usuario u, String nombre, Categoria categoria, boolean activo) {
        Habito h = new Habito(nombre, null, Frecuencia.DIARIO, 1, u, categoria, INICIO);
        h.setActivo(activo);
        em.persist(h);
        em.flush();
        return h;
    }

    private Categoria categoria(Usuario creador) {
        Categoria c = new Categoria(null, "Cat " + System.nanoTime(), null, null, null, false, 0, creador);
        em.persist(c);
        return c;
    }

    /** {@code dias} días seguidos hechos desde el 1-ene-2026. */
    private void diasHechos(Habito h, int dias) {
        for (int i = 0; i < dias; i++) {
            em.persist(new Registro(h, true, null, INICIO.plusDays(i)));
        }
        em.flush();
    }

    private void conseguidos(Usuario u, String... codigos) {
        for (String codigo : codigos) {
            Logro logro = logroDAO.findByCodigo(codigo);
            assertNotNull(logro, "no existe " + codigo);
            em.persist(new UsuarioLogro(u, logro));
        }
        em.flush();
    }

    private void sesion(Usuario u, LocalDate dia, int objetivoMin, EstadoSesion estado) {
        SesionEnfoque s = new SesionEnfoque();
        s.setUsuario(u);
        s.setClave(UUID.randomUUID());
        s.setInicioUtc(dia.atTime(10, 0).plusSeconds(sesiones++));
        s.setDuracionSeg(objetivoMin * 60);
        s.setDuracionObjetivoMin(objetivoMin);
        s.setEstado(estado);
        s.setDia(dia);
        s.setAporteEstado(EstadoAporte.SIN_DESTINO);
        s.setCreadoEn(dia.atTime(12, 0));
        em.persist(s);
        em.flush();
    }

    private LocalDate hoyDeMadrid() {
        return LocalDate.now(ZoneId.of("Europe/Madrid"));
    }

    // ── Llamada ─────────────────────────────────────────────

    private JsonNode respuesta(Usuario u, int idDelCamino, String app, int estado) throws Exception {
        String cuerpo = mockMvc.perform(get("/api/gamificacion/logros/progreso/" + idDelCamino)
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(u.getUsuarioId(), u.getEmail()))
                        .header("X-Norday-App", app))
                .andExpect(status().is(estado))
                .andReturn().getResponse().getContentAsString();
        // Un 403 lleva un texto, no JSON.
        return estado == 200 ? json.readTree(cuerpo) : null;
    }

    /** Las series de la respuesta, por nombre y en el orden en que llegan. */
    private Map<String, JsonNode> progreso(Usuario u, String app) throws Exception {
        em.flush();
        Map<String, JsonNode> porSerie = new LinkedHashMap<>();
        for (JsonNode serie : respuesta(u, u.getUsuarioId(), app, 200)) {
            porSerie.put(serie.get("serie").asText(), serie);
        }
        return porSerie;
    }

    // ── Tests ───────────────────────────────────────────────

    @Test
    void habitoDe42Dias_conRacha3a40_oro_ySiguienteRacha45ConFaltan3() throws Exception {
        Usuario u = usuario("habitos");
        diasHechos(habito(u, "Leer", null, true), 42);
        conseguidos(u, "RACHA_3", "RACHA_7", "RACHA_10", "RACHA_15", "RACHA_20", "RACHA_25",
                "RACHA_30", "RACHA_35", "RACHA_40");

        JsonNode dias = progreso(u, "habitos").get("DIAS_HABITO");

        assertEquals("habitos", dias.get("app").asText());
        assertEquals(42, dias.get("valor").asInt());
        assertEquals("ORO", dias.get("medalla").asText());
        assertEquals("RACHA_45", dias.get("siguiente").get("codigo").asText());
        assertEquals(45, dias.get("siguiente").get("escalon").asInt());
        assertEquals("ORO", dias.get("siguiente").get("medalla").asText());
        assertEquals(3, dias.get("siguiente").get("faltan").asInt());
    }

    @Test
    void lasDiasDelHabitoQueMasLleva_noSumanLosDeVarios() throws Exception {
        Usuario u = usuario("habitos");
        diasHechos(habito(u, "A", null, true), 5);
        diasHechos(habito(u, "B", null, false), 8);

        assertEquals(8, progreso(u, "habitos").get("DIAS_HABITO").get("valor").asInt());
    }

    @Test
    void sinNingunLogroDeLaSerie_medallaNula_ySiguienteElPrimerEscalon() throws Exception {
        Usuario u = usuario("habitos");

        JsonNode registros = progreso(u, "habitos").get("REGISTROS");

        assertEquals(0, registros.get("valor").asInt());
        assertTrue(registros.get("medalla").isNull());
        assertEquals("REGISTROS_100", registros.get("siguiente").get("codigo").asText());
        assertEquals(100, registros.get("siguiente").get("faltan").asInt());
    }

    @Test
    void conTodosLosDeRegistros_siguienteNulo_yMedallaOro() throws Exception {
        Usuario u = usuario("habitos");
        conseguidos(u, "REGISTROS_100", "REGISTROS_500", "REGISTROS_1000");

        JsonNode registros = progreso(u, "habitos").get("REGISTROS");

        assertEquals("ORO", registros.get("medalla").asText());
        assertTrue(registros.get("siguiente").isNull());
    }

    @Test
    void habitosActivos_conElLogroYaConseguidoYMenosActivosHoy_bronce_ySiguienteElDeCinco() throws Exception {
        Usuario u = usuario("habitos");
        habito(u, "A", null, true);
        habito(u, "B", null, true);
        habito(u, "Pausado", null, false);
        conseguidos(u, "HABITOS_ACTIVOS_3");

        JsonNode activos = progreso(u, "habitos").get("HABITOS_ACTIVOS");

        assertEquals(2, activos.get("valor").asInt());
        assertEquals("BRONCE", activos.get("medalla").asText());
        assertEquals("HABITOS_ACTIVOS_5", activos.get("siguiente").get("codigo").asText());
        assertEquals(3, activos.get("siguiente").get("faltan").asInt());
    }

    @Test
    void ritmo_noTieneFaltan() throws Exception {
        Usuario u = usuario("habitos");
        habito(u, "A", null, true);

        JsonNode ritmo = progreso(u, "habitos").get("RITMO");

        assertEquals(0, ritmo.get("valor").asInt());
        assertEquals("RITMO_BUENO", ritmo.get("siguiente").get("codigo").asText());
        assertEquals(1, ritmo.get("siguiente").get("escalon").asInt());
        assertTrue(ritmo.get("siguiente").get("faltan").isNull());
    }

    @Test
    void leerElProgreso_noEscribeElRitmo() throws Exception {
        Usuario u = usuario("habitos");
        habito(u, "A", null, true);
        em.flush();
        long antes = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM ritmo").getSingleResult()).longValue();

        progreso(u, "habitos");

        long despues = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM ritmo").getSingleResult()).longValue();
        assertEquals(antes, despues);
    }

    @Test
    void unUsuarioSoloDeHabitos_noRecibeSeriesDeEnfoque_yLasDeHabitosVanEnSuOrden() throws Exception {
        Usuario u = usuario("habitos");

        Map<String, JsonNode> series = progreso(u, "habitos");

        assertEquals(List.of("DIAS_HABITO", "REGISTROS", "HABITOS_ACTIVOS", "CATEGORIAS", "RITMO"),
                new ArrayList<>(series.keySet()));
    }

    @Test
    void conEnfoqueEnUsuarioApp_recibeSusSeries_traslasDeHabitos_conSusValores() throws Exception {
        Usuario u = usuario("enfoque", "habitos");
        LocalDate hoy = hoyDeMadrid();
        sesion(u, hoy.minusDays(2), 120, EstadoSesion.COMPLETADA);
        sesion(u, hoy.minusDays(1), 60, EstadoSesion.COMPLETADA);
        sesion(u, hoy, 25, EstadoSesion.COMPLETADA);
        sesion(u, hoy.minusDays(10), 180, EstadoSesion.PERDIDA); // no cuenta ni como la más larga

        Map<String, JsonNode> series = progreso(u, "enfoque");

        assertEquals(List.of("DIAS_HABITO", "REGISTROS", "HABITOS_ACTIVOS", "CATEGORIAS", "RITMO",
                        "ENFOQUE_DIAS", "ENFOQUE_HORAS", "ENFOQUE_SEGUIDOS", "ENFOQUE_SESION"),
                new ArrayList<>(series.keySet()));
        assertEquals("enfoque", series.get("ENFOQUE_DIAS").get("app").asText());
        assertEquals(3, series.get("ENFOQUE_DIAS").get("valor").asInt());
        // Sin ningún logro otorgado (aquí solo hay sesiones): el siguiente es el primero, y no le falta nada.
        assertTrue(series.get("ENFOQUE_DIAS").get("medalla").isNull());
        assertEquals("ENFOQUE_DIAS_3", series.get("ENFOQUE_DIAS").get("siguiente").get("codigo").asText());
        assertEquals(0, series.get("ENFOQUE_DIAS").get("siguiente").get("faltan").asInt());
        assertEquals(3, series.get("ENFOQUE_HORAS").get("valor").asInt());      // 205 min
        assertEquals(3, series.get("ENFOQUE_SEGUIDOS").get("valor").asInt());
        assertEquals(120, series.get("ENFOQUE_SESION").get("valor").asInt());
    }

    @Test
    void sinSesionesCompletadas_laSesionMasLargaVale0() throws Exception {
        Usuario u = usuario("enfoque");
        sesion(u, hoyDeMadrid(), 90, EstadoSesion.TERMINADA);

        JsonNode sesion = progreso(u, "enfoque").get("ENFOQUE_SESION");

        assertEquals(0, sesion.get("valor").asInt());
        assertEquals("ENFOQUE_SESION_60", sesion.get("siguiente").get("codigo").asText());
    }

    // Una cuenta compartida por cada una que se sacó: lo que otorgan los logros
    // y lo que dice el progreso salen del mismo método.

    @Test
    void cuentaCompartida_diasHechosDe_yTotalRegistros_otorgarYProgresoCoinciden() throws Exception {
        Usuario u = usuario("habitos");
        Habito h = habito(u, "Leer", null, true);
        diasHechos(h, 100);

        List<String> otorgados = logrosHabitosService.evaluarTrasCompletarRegistro(u, h);

        assertTrue(otorgados.contains("RACHA_100"));
        assertFalse(otorgados.contains("RACHA_150"));
        assertTrue(otorgados.contains("REGISTROS_100"));
        Map<String, JsonNode> series = progreso(u, "habitos");
        assertEquals(100, series.get("DIAS_HABITO").get("valor").asInt());
        assertEquals("ORO", series.get("DIAS_HABITO").get("medalla").asText());
        assertEquals("RACHA_150", series.get("DIAS_HABITO").get("siguiente").get("codigo").asText());
        assertEquals(100, series.get("REGISTROS").get("valor").asInt());
        assertEquals("BRONCE", series.get("REGISTROS").get("medalla").asText());
        assertEquals("REGISTROS_500", series.get("REGISTROS").get("siguiente").get("codigo").asText());
    }

    @Test
    void cuentaCompartida_categoriasDistintas_yActivos_otorgarYProgresoCoinciden() throws Exception {
        Usuario u = usuario("habitos");
        habito(u, "A", categoria(u), true);
        habito(u, "B", categoria(u), true);
        habito(u, "C", categoria(u), true);
        habito(u, "D", null, true); // sin categoría: cuenta como activo, no como categoría

        List<String> otorgados = logrosHabitosService.evaluarTrasCrearHabito(u);

        assertTrue(otorgados.contains("HABITOS_ACTIVOS_3"));
        assertFalse(otorgados.contains("HABITOS_ACTIVOS_5"));
        assertTrue(otorgados.contains("CATEGORIAS_3"));
        Map<String, JsonNode> series = progreso(u, "habitos");
        assertEquals(4, series.get("HABITOS_ACTIVOS").get("valor").asInt());
        assertEquals("BRONCE", series.get("HABITOS_ACTIVOS").get("medalla").asText());
        assertEquals(1, series.get("HABITOS_ACTIVOS").get("siguiente").get("faltan").asInt());
        assertEquals(3, series.get("CATEGORIAS").get("valor").asInt());
        assertEquals("BRONCE", series.get("CATEGORIAS").get("medalla").asText());
        assertEquals("CATEGORIAS_5", series.get("CATEGORIAS").get("siguiente").get("codigo").asText());
        assertEquals(2, series.get("CATEGORIAS").get("siguiente").get("faltan").asInt());
    }

    @Test
    void cuentaCompartida_enfoque_diasHorasSeguidosYSesion_otorgarYProgresoCoinciden() throws Exception {
        Usuario u = usuario("enfoque");
        LocalDate hoy = hoyDeMadrid();
        sesion(u, hoy.minusDays(2), 25, EstadoSesion.COMPLETADA);
        sesion(u, hoy.minusDays(1), 60, EstadoSesion.COMPLETADA);
        sesion(u, hoy, 120, EstadoSesion.COMPLETADA);
        SesionEnfoque ultima = em.createQuery("SELECT s FROM SesionEnfoque s WHERE s.usuario = :u AND s.dia = :d",
                SesionEnfoque.class).setParameter("u", u).setParameter("d", hoy).getSingleResult();

        logrosEnfoqueService.evaluar(u, ultima, false);
        em.flush();

        Map<String, JsonNode> series = progreso(u, "enfoque");
        // Lo que otorgó: 3 días, 3 seguidos, 5 horas no (3), sesión de 120.
        assertEquals("BRONCE", series.get("ENFOQUE_DIAS").get("medalla").asText());
        assertEquals(3, series.get("ENFOQUE_DIAS").get("valor").asInt());
        assertEquals("BRONCE", series.get("ENFOQUE_SEGUIDOS").get("medalla").asText());
        assertEquals(3, series.get("ENFOQUE_SEGUIDOS").get("valor").asInt());
        assertTrue(series.get("ENFOQUE_HORAS").get("medalla").isNull());
        assertEquals(2, series.get("ENFOQUE_HORAS").get("siguiente").get("faltan").asInt());
        assertEquals("PLATA", series.get("ENFOQUE_SESION").get("medalla").asText());
        assertEquals(120, series.get("ENFOQUE_SESION").get("valor").asInt());
        assertTrue(series.get("ENFOQUE_SESION").get("siguiente").isNull());
    }

    @Test
    void conElIdDeOtroUsuario_da403() throws Exception {
        Usuario u = usuario("habitos");
        Usuario otro = usuario("habitos");

        respuesta(u, otro.getUsuarioId(), "habitos", 403);
    }
}
