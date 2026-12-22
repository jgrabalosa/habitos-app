package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.conocimiento.config.LogrosConocimientoInitializer;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.UsuarioMonedaService;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los nueve logros de Norday Conocimiento (T-322) por HTTP contra Postgres: la
 * siembra, el premio de la primera lectura con sus monedas aparte, el reintento
 * y las rachas (una lectura que llega tarde y una salvada por el protector).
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
            "CONO_PILDORAS_10", "CONO_50_ACIERTOS", "CONO_NIVEL_COMPLETO", "CONO_TRES_RAMAS");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private ILogroDAO logroDAO;
    @Autowired private LogrosConocimientoInitializer initializer;
    @Autowired private UsuarioMonedaService usuarioMonedaService;
    @Autowired private MascotaService mascotaService;

    @MockitoSpyBean private RelojConocimiento reloj;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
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
    void losNueveExistenAlArrancarSueltosYDeConocimiento() {
        for (String codigo : CODIGOS) {
            Logro logro = logroDAO.findByCodigo(codigo);
            assertNotNull(logro, "falta " + codigo);
            assertEquals("conocimiento", logro.getOrigenApp(), codigo);
            assertNull(logro.getSerie(), codigo);
            assertNull(logro.getEscalon(), codigo);
            assertNull(logro.getMedalla(), codigo);
        }
        assertEquals(50, logroDAO.findByCodigo("CONO_PRIMERA_PILDORA").getPuntos());
        assertEquals(250, logroDAO.findByCodigo("CONO_RACHA_30").getPuntos());
    }

    @Test
    void volverAEjecutarElInitializerNoCreaMas() {
        long antes = logrosDeConocimiento();
        initializer.run();
        em.flush();
        assertEquals(9, antes);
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

    private void reto(Pildora p, String marca, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
    }
}
