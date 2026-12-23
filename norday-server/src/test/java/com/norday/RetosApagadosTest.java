package com.norday;

import com.norday.conocimiento.config.LogrosConocimientoInitializer;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.service.CumplimientoDiarioConocimiento;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.LogrosConocimientoService;
import com.norday.conocimiento.service.PildorasHechasService;
import com.norday.conocimiento.service.ProgresoSeriesConocimiento;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.model.AvanceDeHoy;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.service.MascotaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Con los retos apagados (ParametrosConocimiento.RETOS_ACTIVOS, como sale hoy)
 * ni se enseñan ni cuentan, aunque el contenido los traiga y el usuario tenga
 * repasos de antes. El usuario lleva seis vencidos y cuatro días de uso: con
 * los retos encendidos, frenaría.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RetosApagadosTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 11, 21);
    private static final Set<String> DE_RETOS = Set.of("CONO_PRIMER_ACIERTO", "CONO_PRIMER_REPASO",
            "CONO_PRIMERA_A_7_DIAS", "CONO_DEL_FALLO", "CONO_MEMORIA_10", "CONO_MEMORIA_25", "CONO_MEMORIA_40",
            "CONO_50_ACIERTOS", "CONO_150_ACIERTOS", "CONO_300_ACIERTOS");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private MascotaService mascotaService;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private CumplimientoDiarioConocimiento cumplimiento;
    @Autowired private ProgresoSeriesConocimiento progresoSeries;
    @Autowired private LogrosConocimientoService logrosService;
    @Autowired private LogrosConocimientoInitializer initializer;
    @Autowired private ILogroDAO logroDAO;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Temario ruta;
    private int contador;
    private Reto vencido;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
        usuario = nuevoUsuario();
        String sufijo = String.valueOf(System.nanoTime());
        Categoria rama = new Categoria("RAMA_APA_" + sufijo, "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-apa-" + sufijo, rama, "Ruta de prueba", null, 1);
        em.persist(ruta);
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        for (int i = 0; i < 4; i++) {
            lecturaDe(pildora(), HOY.minusDays(i));
        }
        Pildora vieja = pildora();
        lecturaDe(vieja, HOY.minusDays(3));
        for (int i = 0; i < 6; i++) {
            vencido = reto(vieja, "v" + i, false);
            em.persist(new UsuarioReto(usuario, vencido, LocalDateTime.of(2026, 11, 19, 23, 0)));
        }
        em.flush();
        em.clear();
    }

    @Test
    void saleApagado() {
        assertFalse(retos.activos());
    }

    @Test
    void niFrenaNiEnseñaElRetoAlAbrirla() throws Exception {
        Pildora nueva = pildora();
        reto(nueva, "inm", true);
        em.flush();
        em.clear();

        pedir(get("/api/conocimiento/pildoras/" + nueva.getPildoraId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retoInmediato").value(org.hamcrest.Matchers.nullValue()));

        doReturn(true).when(retos).activos();
        pedir(get("/api/conocimiento/pildoras/" + nueva.getPildoraId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("BANDEJA_LLENA"));
    }

    @Test
    void leerNoProgramaRetosYQuedaHecha() throws Exception {
        Pildora p = pildora();
        reto(p, "inm", true);
        reto(p, "a", false);
        em.flush();
        em.clear();
        String cuerpo = "{\"clave\":\"" + UUID.randomUUID() + "\",\"pildoraId\":" + p.getPildoraId()
                + ",\"leidaUtc\":\"2026-11-21T21:29:00Z\"}";

        for (int envio = 0; envio < 2; envio++) {
            pedir(post("/api/conocimiento/lecturas").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(envio == 0 ? status().isCreated() : status().isOk())
                    .andExpect(jsonPath("$.retoInmediato").value(org.hamcrest.Matchers.nullValue()))
                    .andExpect(jsonPath("$.retosProgramados").value(0))
                    .andExpect(jsonPath("$.diasRetos.length()").value(0))
                    .andExpect(jsonPath("$.estado").value("HECHA"));
        }
        assertEquals(0L, em.createQuery("SELECT COUNT(ur) FROM UsuarioReto ur WHERE ur.reto.pildora.pildoraId = :p",
                Long.class).setParameter("p", p.getPildoraId()).getSingleResult());
        assertTrue(hechasService.progreso(usuario.getUsuarioId()).hechas().contains(p.getPildoraId()));
    }

    @Test
    void laBandejaEstaVaciaYContestarEs409() throws Exception {
        pedir(get("/api/conocimiento/bandeja"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendientes").value(0))
                .andExpect(jsonPath("$.faltan").value(0))
                .andExpect(jsonPath("$.retos.length()").value(0));
        pedir(post("/api/conocimiento/retos/" + vencido.getRetoId() + "/respuestas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"opcion\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("RETO_NO_PENDIENTE"));
    }

    @Test
    void leerHoyBastaParaCumplir() {
        assertEquals(AvanceDeHoy.COMPLETO, cumplimiento.comoVaHoy(usuario.getUsuarioId()));
        doReturn(true).when(retos).activos();
        assertEquals(AvanceDeHoy.EMPEZADO, cumplimiento.comoVaHoy(usuario.getUsuarioId()));
    }

    /** Las de los subtemas dependen del contenido de la prueba: aquí no se miran. */
    private Set<String> seriesFijas() {
        Set<String> series = new HashSet<>(progresoSeries.valores(usuario.getUsuarioId()).keySet());
        series.removeIf(s -> s.startsWith("CONO_SUBTEMA_"));
        return series;
    }

    @Test
    void susLogrosNoEstanActivosYVuelvenAlEncenderlos() {
        for (Logro logro : logroDAO.findAll()) {
            if ("conocimiento".equals(logro.getOrigenApp()) && logro.getCodigo().startsWith("CONO_")) {
                assertEquals(!DE_RETOS.contains(logro.getCodigo()), logro.isActivo(), logro.getCodigo());
            }
        }
        assertEquals(Set.of("CONO_RACHA", "CONO_DIAS", "CONO_PILDORAS", "CONO_RUTAS"),
                seriesFijas());

        doReturn(true).when(retos).activos();
        initializer.run();
        for (String codigo : DE_RETOS) {
            assertTrue(logroDAO.findByCodigo(codigo).isActivo(), codigo);
        }
        assertEquals(6, seriesFijas().size());
    }

    @Test
    void unaRutaLeidaEnteraDaSuLogroSinContestarNada() {
        for (Pildora p : em.createQuery("SELECT p FROM Pildora p WHERE p.temario = :t", Pildora.class)
                .setParameter("t", ruta).getResultList()) {
            reto(p, "inm", true);
        }
        em.flush();
        em.clear();

        logrosService.evaluar(em.find(Usuario.class, usuario.getUsuarioId()), Set.of());

        assertEquals(1L, em.createQuery("SELECT COUNT(ul) FROM UsuarioLogro ul "
                        + "WHERE ul.usuario.usuarioId = :u AND ul.logro.codigo = 'CONO_RUTAS_1'", Long.class)
                .setParameter("u", usuario.getUsuarioId()).getSingleResult());
    }

    // --- ayudas ---

    private ResultActions pedir(MockHttpServletRequestBuilder peticion) throws Exception {
        return mockMvc.perform(peticion.header("Authorization",
                "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail())));
    }

    private void lecturaDe(Pildora p, LocalDate dia) {
        em.persist(new LecturaPildora(usuario, p, UUID.randomUUID(), dia, dia.atTime(12, 0)));
    }

    private Pildora pildora() {
        contador++;
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
        p.setCodigo("pildora-apa-" + System.nanoTime() + "-" + contador);
        p.setTemario(ruta);
        p.setNivel(1);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    private Reto reto(Pildora p, String marca, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra"), 0, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
        return reto;
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Apagados");
        u.setUsername("test-apa-" + System.nanoTime());
        u.setEmail("test-apa-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.of(2026, 11, 1, 8, 0));
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
