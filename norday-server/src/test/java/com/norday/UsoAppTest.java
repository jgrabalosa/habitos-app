package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.ExportacionDatosService;
import com.norday.core.service.UsoAppService;
import com.norday.core.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * usuario_app contra Postgres de verdad: el upsert del servicio, la anotación
 * desde el filtro JWT, el endpoint, y el borrado y la exportación de la cuenta
 * (con la clave ajena real). El @Transactional deshace todo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UsoAppTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 4);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UsoAppService usoAppService;
    @Autowired private UsuarioService usuarioService;
    @Autowired private ExportacionDatosService exportacionDatosService;

    @PersistenceContext
    private EntityManager em;

    /**
     * El servicio recuerda en memoria el último día anotado por usuario y app.
     * Otros tests del mismo contexto de Spring pueden haber anotado hoy un id
     * que aquí se repite (cada contexto nuevo rehace el esquema y los ids
     * vuelven a empezar): sin vaciarlo, este test depende del orden.
     */
    @BeforeEach
    void olvidarLoAnotado() {
        ((java.util.Map<?, ?>) ReflectionTestUtils.getField(usoAppService, "ultimoDiaAnotado")).clear();
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test UsoApp");
        u.setUsername("test-usoapp-" + System.nanoTime());
        u.setEmail("test-usoapp-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        return u;
    }

    private MockHttpServletRequestBuilder peticion(Usuario u, int idDelCamino, String app) {
        MockHttpServletRequestBuilder p = get("/api/usuarios/" + idDelCamino + "/apps")
                .header("Authorization", "Bearer " + jwtUtil.generateToken(u.getUsuarioId(), u.getEmail()));
        if (app != null) {
            p = p.header("X-Norday-App", app);
        }
        return p;
    }

    private List<?> filas(Usuario u, String app) {
        em.flush();
        return em.createNativeQuery("SELECT primer_uso, ultimo_uso FROM usuario_app "
                        + "WHERE usuario_id = ?1 AND app = ?2")
                .setParameter(1, u.getUsuarioId()).setParameter(2, app).getResultList();
    }

    private long contar(Usuario u) {
        em.flush();
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM usuario_app WHERE usuario_id = ?1")
                .setParameter(1, u.getUsuarioId()).getSingleResult()).longValue();
    }

    @Test
    void elServicio_creaLaFila_ySubeSoloElUltimoUsoAlDiaSiguiente() {
        Usuario u = nuevoUsuario();

        usoAppService.anotar(u.getUsuarioId(), "enfoque", DIA);
        usoAppService.anotar(u.getUsuarioId(), "enfoque", DIA.plusDays(3));

        List<?> filas = filas(u, "enfoque");
        assertEquals(1, filas.size());
        Object[] fila = (Object[]) filas.get(0);
        assertEquals(DIA.toString(), fila[0].toString());
        assertEquals(DIA.plusDays(3).toString(), fila[1].toString());
    }

    @Test
    void elServicio_conAppNula_noAnotaNada() {
        Usuario u = nuevoUsuario();

        usoAppService.anotar(u.getUsuarioId(), null, DIA);

        assertEquals(0, contar(u));
    }

    @Test
    void appsDe_vienenOrdenadasPorPrimerUso() {
        Usuario u = nuevoUsuario();
        usoAppService.anotar(u.getUsuarioId(), "enfoque", DIA);
        usoAppService.anotar(u.getUsuarioId(), "habitos", DIA.minusDays(10));
        em.flush();
        em.clear();

        var apps = usoAppService.appsDe(u.getUsuarioId());

        assertEquals(List.of("habitos", "enfoque"), apps.stream().map(a -> a.getApp()).toList());
    }

    @Test
    void peticionAutenticadaConCabeceraEnfoque_anotaEnfoque() throws Exception {
        Usuario u = nuevoUsuario();

        mockMvc.perform(peticion(u, u.getUsuarioId(), "enfoque")).andExpect(status().isOk());

        assertEquals(1, filas(u, "enfoque").size());
        assertEquals(0, filas(u, "habitos").size());
    }

    @Test
    void peticionSinCabecera_anotaHabitos() throws Exception {
        Usuario u = nuevoUsuario();

        mockMvc.perform(peticion(u, u.getUsuarioId(), null)).andExpect(status().isOk());

        assertEquals(1, filas(u, "habitos").size());
        assertEquals(1, contar(u));
    }

    @Test
    void peticionConCabeceraDesconocida_noAnotaNada() throws Exception {
        Usuario u = nuevoUsuario();

        mockMvc.perform(peticion(u, u.getUsuarioId(), "otra-app")).andExpect(status().isOk());

        assertEquals(0, contar(u));
    }

    @Test
    void elEndpoint_devuelveLasAppsDelUsuario() throws Exception {
        Usuario u = nuevoUsuario();
        usoAppService.anotar(u.getUsuarioId(), "habitos", DIA.minusDays(30));
        usoAppService.anotar(u.getUsuarioId(), "enfoque", DIA.minusDays(5));
        usoAppService.anotar(u.getUsuarioId(), "enfoque", DIA);

        mockMvc.perform(peticion(u, u.getUsuarioId(), "habitos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].app").value("habitos"))
                .andExpect(jsonPath("$[0].primerUso").value(DIA.minusDays(30).toString()))
                .andExpect(jsonPath("$[1].app").value("enfoque"))
                .andExpect(jsonPath("$[1].primerUso").value(DIA.minusDays(5).toString()))
                .andExpect(jsonPath("$[1].ultimoUso").value(DIA.toString()));
    }

    @Test
    void elEndpoint_conElIdDeOtroUsuario_da403() throws Exception {
        Usuario u = nuevoUsuario();
        Usuario otro = nuevoUsuario();
        usoAppService.anotar(otro.getUsuarioId(), "enfoque", DIA);

        mockMvc.perform(peticion(u, otro.getUsuarioId(), null)).andExpect(status().isForbidden());
    }

    @Test
    void eliminarCuenta_borraSusFilas_sinRevientarPorLaClaveAjena() {
        Usuario u = nuevoUsuario();
        int id = u.getUsuarioId();
        usoAppService.anotar(id, "habitos", DIA);
        usoAppService.anotar(id, "enfoque", DIA);
        assertEquals(2, contar(u));
        em.clear();

        usuarioService.eliminarCuenta(id);
        em.flush();

        assertNull(em.find(Usuario.class, id));
        assertEquals(0, contar(u));
    }

    @Test
    @SuppressWarnings("unchecked")
    void laExportacion_llevaLasApps() {
        Usuario u = nuevoUsuario();
        usoAppService.anotar(u.getUsuarioId(), "enfoque", DIA);
        em.flush();
        em.clear();

        Map<String, Object> datos = exportacionDatosService.exportar(u.getUsuarioId());
        Map<String, Object> seccion = (Map<String, Object>) datos.get("usoApps");
        List<Map<String, Object>> apps = (List<Map<String, Object>>) seccion.get("apps");

        assertEquals(1, apps.size());
        assertEquals(Map.of("app", "enfoque", "primerUso", DIA.toString(), "ultimoUso", DIA.toString()),
                apps.get(0));
    }
}
