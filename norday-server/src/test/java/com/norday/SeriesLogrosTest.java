package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.enfoque.config.LogrosEnfoqueInitializer;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.habitos.config.LogrosHabitosInitializer;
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
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-121b: las series de medallas de los logros, los cuatro logros nuevos de
 * constancia y el catálogo por usuario (compartidos + apps de usuario_app).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SeriesLogrosTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 4);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private ILogroDAO logroDAO;
    @Autowired private LogrosHabitosInitializer initHabitos;
    @Autowired private LogrosEnfoqueInitializer initEnfoque;

    @PersistenceContext
    private EntityManager em;

    private void serie(String codigo, String serie, Integer escalon, String medalla) {
        Logro l = logroDAO.findByCodigo(codigo);
        assertNotNull(l, "no existe " + codigo);
        assertEquals(serie, l.getSerie(), codigo);
        assertEquals(escalon, l.getEscalon(), codigo);
        assertEquals(medalla, l.getMedalla(), codigo);
    }

    @Test
    void trasArrancar_losLogrosTienenSuSerie() {
        serie("RACHA_7", "DIAS_HABITO", 7, "BRONCE");
        serie("RACHA_365", "DIAS_HABITO", 365, "DIAMANTE");
        serie("RACHA_30", "DIAS_HABITO", 30, "PLATA");
        serie("RACHA_35", "DIAS_HABITO", 35, "ORO");
        serie("RITMO_FUERTE", "RITMO", 2, "PLATA");
        serie("ENFOQUE_HORAS_500", "ENFOQUE_HORAS", 500, "DIAMANTE");
        serie("ENFOQUE_SESION_120", "ENFOQUE_SESION", 120, "PLATA");
        serie("PRIMEROS_PASOS", null, null, null);
        serie("RACHA_RECUPERADA", null, null, null);
    }

    @Test
    void unLogroConLasTresANull_lasRecibeAlVolverAEjecutarElInitializer_ySoloEsas() {
        Logro l = logroDAO.findByCodigo("RACHA_50");
        String nombre = l.getNombre();
        String descripcion = l.getDescripcion();
        int puntos = l.getPuntos();
        l.setSerie(null);
        l.setEscalon(null);
        l.setMedalla(null);
        l.setNombre("Nombre tocado a mano");
        logroDAO.update(l);
        em.flush();
        em.clear();

        initHabitos.run();
        em.flush();
        em.clear();

        serie("RACHA_50", "DIAS_HABITO", 50, "ORO");
        Logro despues = logroDAO.findByCodigo("RACHA_50");
        assertEquals("Nombre tocado a mano", despues.getNombre(), "el nombre no se toca");
        assertEquals(descripcion, despues.getDescripcion());
        assertEquals(puntos, despues.getPuntos());
        assertNotEquals(nombre, despues.getNombre());
    }

    @Test
    void unLogroDeEnfoqueConLasTresANull_lasRecibeAlVolverAEjecutarElInitializer() {
        Logro l = logroDAO.findByCodigo("ENFOQUE_DIAS_100");
        l.setSerie(null);
        l.setEscalon(null);
        l.setMedalla(null);
        logroDAO.update(l);
        em.flush();
        em.clear();

        initEnfoque.run();
        em.flush();
        em.clear();

        serie("ENFOQUE_DIAS_100", "ENFOQUE_DIAS", 100, "DIAMANTE");
    }

    @Test
    void existenLosCuatroLogrosNuevos_con250() {
        for (int n : new int[]{150, 200, 250, 300}) {
            Logro l = logroDAO.findByCodigo("RACHA_" + n);
            assertNotNull(l, "RACHA_" + n);
            assertEquals(250, l.getPuntos());
            assertEquals("Constancia", l.getCategoria());
            assertEquals("Dificil", l.getNivel());
            assertEquals("habitos", l.getOrigenApp());
            assertTrue(l.isActivo());
            serie("RACHA_" + n, "DIAS_HABITO", n, "DIAMANTE");
        }
    }

    @Test
    void cuantosLogrosTieneCadaSerie() {
        Map<String, Integer> cuenta = new TreeMap<>();
        for (Logro l : logroDAO.findAll()) {
            if (l.getSerie() != null) cuenta.merge(l.getSerie(), 1, Integer::sum);
        }
        Map<String, Integer> esperado = new TreeMap<>();
        esperado.put("DIAS_HABITO", 25);
        esperado.put("REGISTROS", 3);
        esperado.put("HABITOS_ACTIVOS", 2);
        esperado.put("CATEGORIAS", 2);
        esperado.put("RITMO", 3);
        esperado.put("ENFOQUE_DIAS", 4);
        esperado.put("ENFOQUE_SEGUIDOS", 3);
        esperado.put("ENFOQUE_HORAS", 4);
        esperado.put("ENFOQUE_SESION", 2);
        esperado.put("CONO_MEMORIA", 3);
        esperado.put("CONO_ACIERTOS", 3);
        esperado.put("CONO_RACHA", 3);
        esperado.put("CONO_DIAS", 3);
        esperado.put("CONO_PILDORAS", 3);
        esperado.put("CONO_RUTAS", 2);
        assertEquals(esperado, cuenta);
    }

    // ── Catálogo por usuario ───────────────────────────────

    @Test
    void conSoloHabitos_noTraeLosDeEnfoque_peroSiLosCompartidos() throws Exception {
        Usuario u = usuario();
        insertarUso(u, "habitos");

        JsonNode catalogo = catalogo(u, u.getUsuarioId());

        assertTrue(hay(catalogo, "RACHA_7"));
        assertTrue(hay(catalogo, "MASCOTA_CRIA"), "los compartidos siempre");
        assertFalse(hay(catalogo, "ENFOQUE_PRIMERA_SESION"));
        assertFalse(hay(catalogo, "ENFOQUE_HORAS_500"));
        assertEquals("DIAS_HABITO", catalogo.get(indice(catalogo, "RACHA_7")).path("serie").asText());
        assertEquals(7, catalogo.get(indice(catalogo, "RACHA_7")).path("escalon").asInt());
        assertEquals("BRONCE", catalogo.get(indice(catalogo, "RACHA_7")).path("medalla").asText());
    }

    @Test
    void conHabitosYEnfoque_traeTambienLosDeEnfoque() throws Exception {
        Usuario u = usuario();
        insertarUso(u, "habitos");
        insertarUso(u, "enfoque");

        JsonNode catalogo = catalogo(u, u.getUsuarioId());

        assertTrue(hay(catalogo, "RACHA_7"));
        assertTrue(hay(catalogo, "ENFOQUE_PRIMERA_SESION"));
        assertTrue(hay(catalogo, "MASCOTA_CRIA"));
    }

    @Test
    void sinFilasEnUsuarioApp_recibeCompartidosYHabitos() throws Exception {
        Usuario u = usuario();
        em.createNativeQuery("DELETE FROM usuario_app WHERE usuario_id = ?1")
                .setParameter(1, u.getUsuarioId()).executeUpdate();

        JsonNode catalogo = catalogo(u, u.getUsuarioId());

        assertTrue(hay(catalogo, "RACHA_7"));
        assertTrue(hay(catalogo, "MASCOTA_CRIA"));
        assertFalse(hay(catalogo, "ENFOQUE_PRIMERA_SESION"));
    }

    @Test
    void conOtroUsuario_403() throws Exception {
        Usuario u = usuario();
        Usuario otro = usuario();

        mockMvc.perform(get("/api/gamificacion/logros/catalogo/usuario/" + otro.getUsuarioId())
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(u.getUsuarioId(), u.getEmail())))
                .andExpect(status().isForbidden());
    }

    /**
     * Directo a la tabla: UsoAppService recuerda en memoria qué pares ya
     * anotó hoy, y un id repetido entre contextos de test saltaría la escritura.
     */
    private void insertarUso(Usuario u, String app) {
        em.createNativeQuery("INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso) "
                        + "VALUES (?1, ?2, ?3, ?3) ON CONFLICT DO NOTHING")
                .setParameter(1, u.getUsuarioId()).setParameter(2, app).setParameter(3, DIA)
                .executeUpdate();
        em.flush();
    }

    private JsonNode catalogo(Usuario autenticado, int idDelCamino) throws Exception {
        String respuesta = mockMvc.perform(get("/api/gamificacion/logros/catalogo/usuario/" + idDelCamino)
                        .header("Authorization", "Bearer "
                                + jwtUtil.generateToken(autenticado.getUsuarioId(), autenticado.getEmail())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta);
    }

    private static int indice(JsonNode catalogo, String codigo) {
        for (int i = 0; i < catalogo.size(); i++) {
            if (codigo.equals(catalogo.get(i).path("codigo").asText())) return i;
        }
        fail("no está en el catálogo: " + codigo);
        return -1;
    }

    private static boolean hay(JsonNode catalogo, String codigo) {
        for (JsonNode l : catalogo) {
            if (codigo.equals(l.path("codigo").asText())) return true;
        }
        return false;
    }

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Series Logros");
        u.setUsername("test-series-" + System.nanoTime());
        u.setEmail("test-series-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        return u;
    }
}
