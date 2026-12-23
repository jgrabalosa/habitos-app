package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Terminar una píldora (T-317) por HTTP contra Postgres de verdad: la lectura,
 * su premio una vez por píldora, los retos programados, el día de la lectura,
 * el tope diario y el reintento con la misma clave.
 *
 * «Ahora» es el 21-nov-2026 a las 21:30Z: las 22:30 en Madrid, día 21. La
 * medianoche de Madrid de ese día es a las 23:00Z.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LecturasConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 11, 21);
    private static final LocalDateTime MEDIANOCHE_MADRID = LocalDateTime.of(2026, 11, 21, 23, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private UsuarioMonedaService usuarioMonedaService;
    @Autowired private MascotaService mascotaService;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Usuario otro;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
        doReturn(true).when(retos).activos();
        usuario = nuevoUsuario("a");
        otro = nuevoUsuario("b");
        String sufijo = String.valueOf(System.nanoTime());
        Categoria rama = new Categoria("RAMA_LEC_" + sufijo, "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-lec-" + sufijo, rama, "Ruta de prueba", null, 1);
        em.persist(ruta);
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        em.flush();
        em.clear();
    }

    // --- 1 a 4. La lectura, el reintento y la relectura ---

    @Test
    void unaLecturaNuevaPagaProgramaYDevuelveElInmediatoSinLaCorrecta() throws Exception {
        Pildora p = pildoraConRetos();
        Reto inmediato = retoDe(p, true);
        int saldoAntes = saldo();
        UUID clave = UUID.randomUUID();
        em.flush();
        em.clear();

        enviar(usuario, clave.toString(), p.getPildoraId(), "2026-11-21T21:29:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(5))
                .andExpect(jsonPath("$.premio.xp").value(1))
                .andExpect(jsonPath("$.premio.topeAlcanzado").value(false))
                // T-322: la primera píldora trae su logro (50 monedas aparte de premio.monedas).
                .andExpect(jsonPath("$.premio.logros.length()").value(1))
                .andExpect(jsonPath("$.premio.logros[0]").value("CONO_PRIMERA_PILDORA"))
                .andExpect(jsonPath("$.retosProgramados").value(2))
                .andExpect(jsonPath("$.diasRetos.length()").value(2))
                .andExpect(jsonPath("$.diasRetos[0]").value(1))
                .andExpect(jsonPath("$.diasRetos[1]").value(7))
                .andExpect(jsonPath("$.estado").value("FALTA_RETO"))
                .andExpect(jsonPath("$.retoInmediato.id").value(inmediato.getRetoId()))
                .andExpect(jsonPath("$.retoInmediato.opciones.length()").value(3))
                .andExpect(jsonPath("$.retoInmediato.indiceCorrecta").doesNotExist())
                .andExpect(jsonPath("$.retoInmediato.explicacion").doesNotExist());
        em.flush();
        em.clear();

        assertEquals(LocalDateTime.of(2026, 11, 21, 21, 29), venceDe(p, "inm"));
        assertEquals(MEDIANOCHE_MADRID, venceDe(p, "a"));
        assertEquals(MEDIANOCHE_MADRID.plusDays(6), venceDe(p, "b"));
        // 5 de la lectura y 50 de CONO_PRIMERA_PILDORA (T-322).
        assertEquals(saldoAntes + 5 + 50, saldo());
    }

    @Test
    void elMismoEnvioOtraVezDevuelveElMismoCuerpoSinPagarNiDuplicar() throws Exception {
        Pildora p = pildoraConRetos();
        int saldoAntes = saldo();
        String clave = UUID.randomUUID().toString();
        em.flush();
        em.clear();

        MvcResult primero = enviar(usuario, clave, p.getPildoraId(), "2026-11-21T21:29:00Z")
                .andExpect(status().isCreated()).andReturn();
        em.flush();
        em.clear();
        MvcResult segundo = enviar(usuario, clave, p.getPildoraId(), "2026-11-21T21:29:00Z")
                .andExpect(status().isOk()).andReturn();
        em.flush();
        em.clear();

        assertEquals(primero.getResponse().getContentAsString(), segundo.getResponse().getContentAsString());
        assertEquals(1, filasDeLectura(p));
        // 5 de la lectura y 50 de CONO_PRIMERA_PILDORA (T-322): una sola vez.
        assertEquals(saldoAntes + 5 + 50, saldo());
        assertEquals(3, filasDeRepaso(p));
    }

    @Test
    void laMismaClaveConOtraPildoraOdeOtraCuentaEsUn409() throws Exception {
        Pildora p = pildoraConRetos();
        Pildora otraPildora = pildoraConRetos();
        String clave = UUID.randomUUID().toString();
        em.flush();
        em.clear();

        enviar(usuario, clave, p.getPildoraId(), "2026-11-21T21:29:00Z").andExpect(status().isCreated());
        em.flush();
        em.clear();

        enviar(usuario, clave, otraPildora.getPildoraId(), "2026-11-21T21:29:00Z")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("CLAVE_REUTILIZADA"));
        enviar(otro, clave, p.getPildoraId(), "2026-11-21T21:29:00Z")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("CLAVE_REUTILIZADA"));
    }

    @Test
    void releerConOtraClaveNoPagaNiProgramaPeroCuentaComoLectura() throws Exception {
        Pildora p = pildoraConRetos();
        em.flush();
        em.clear();

        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), "2026-11-21T20:00:00Z")
                .andExpect(status().isCreated());
        em.flush();
        em.clear();
        int saldoTras = saldo();

        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(0))
                .andExpect(jsonPath("$.premio.xp").value(0))
                .andExpect(jsonPath("$.retosProgramados").value(0))
                .andExpect(jsonPath("$.diasRetos").isEmpty());
        em.flush();
        em.clear();

        assertEquals(2, filasDeLectura(p));
        assertEquals(3, filasDeRepaso(p));
        assertEquals(saldoTras, saldo());
    }

    @Test
    void elReintentoDeLaPrimeraLecturaDespuesDeReleerDevuelveSusRetosProgramados() throws Exception {
        Pildora p = pildoraConRetos();
        String primera = UUID.randomUUID().toString();
        em.flush();
        em.clear();

        enviar(usuario, primera, p.getPildoraId(), "2026-11-21T20:00:00Z").andExpect(status().isCreated());
        em.flush();
        em.clear();
        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated());
        em.flush();
        em.clear();

        enviar(usuario, primera, p.getPildoraId(), "2026-11-21T20:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.premio.monedas").value(5))
                .andExpect(jsonPath("$.retosProgramados").value(2))
                .andExpect(jsonPath("$.diasRetos[1]").value(7));
    }

    // --- 5. El día ---

    @Test
    void elDiaEsElDeLaLecturaNoElDelEnvio() throws Exception {
        Pildora ayer = pildoraConRetos();
        Pildora madrugada = pildoraConRetos();
        Pildora futura = pildoraConRetos();
        Pildora antigua = pildoraConRetos();
        UUID claveAyer = UUID.randomUUID();
        UUID claveMadrugada = UUID.randomUUID();
        UUID claveFutura = UUID.randomUUID();
        UUID claveAntigua = UUID.randomUUID();
        em.flush();
        em.clear();

        enviar(usuario, claveAyer.toString(), ayer.getPildoraId(), "2026-11-20T21:30:00Z")
                .andExpect(status().isCreated());
        enviar(usuario, claveMadrugada.toString(), madrugada.getPildoraId(), "2026-11-20T23:30:00Z")
                .andExpect(status().isCreated());
        enviar(usuario, claveFutura.toString(), futura.getPildoraId(), "2026-11-22T21:30:00Z")
                .andExpect(status().isCreated());
        enviar(usuario, claveAntigua.toString(), antigua.getPildoraId(), "2026-11-13T21:30:00Z")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("LECTURA_ANTIGUA"));
        em.flush();
        em.clear();

        assertEquals(HOY.minusDays(1), lecturaDAO.findByClave(claveAyer).getDia());
        assertEquals(HOY, lecturaDAO.findByClave(claveMadrugada).getDia());
        assertEquals(HOY, lecturaDAO.findByClave(claveFutura).getDia());
        assertEquals(LocalDateTime.of(2026, 11, 21, 21, 30), lecturaDAO.findByClave(claveFutura).getLeidaEn());
        assertNull(lecturaDAO.findByClave(claveAntigua));
        assertEquals(0, filasDeLectura(antigua));
        assertEquals(0, filasDeRepaso(antigua));

        // Se cuenta desde el día de la lectura: el primero de la de ayer vence
        // al empezar hoy en Madrid (las 23:00Z del día 20), y el segundo, seis después.
        assertEquals(LocalDateTime.of(2026, 11, 20, 23, 0), venceDe(ayer, "a"));
        assertEquals(LocalDateTime.of(2026, 11, 26, 23, 0), venceDe(ayer, "b"));
    }

    // --- 6. El tope ---

    @Test
    void conCincuentaYOchoMonedasPagadasLaSiguientePagaDosYLaOtraNada() throws Exception {
        lecturaPagada(58, 0);
        Pildora a = pildoraConRetos();
        Pildora b = pildoraConRetos();
        em.flush();
        em.clear();

        enviar(usuario, UUID.randomUUID().toString(), a.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(2))
                .andExpect(jsonPath("$.premio.topeAlcanzado").value(true));
        em.flush();
        em.clear();
        enviar(usuario, UUID.randomUUID().toString(), b.getPildoraId(), "2026-11-21T21:10:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(0))
                .andExpect(jsonPath("$.premio.xp").value(0))
                .andExpect(jsonPath("$.premio.topeAlcanzado").value(true));
    }

    @Test
    void elTopeDeXpRecortaAUnoConOnceYANadaConDoce() throws Exception {
        lecturaPagada(0, 11);
        Pildora a = pildoraConRetos();
        em.flush();
        em.clear();

        enviar(usuario, UUID.randomUUID().toString(), a.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(5))
                .andExpect(jsonPath("$.premio.xp").value(1));
        em.flush();
        em.clear();

        // Ya van 12: la siguiente paga monedas pero ni un XP.
        Pildora b = pildoraConRetos();
        em.flush();
        em.clear();
        enviar(usuario, UUID.randomUUID().toString(), b.getPildoraId(), "2026-11-21T21:10:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.premio.monedas").value(5))
                .andExpect(jsonPath("$.premio.xp").value(0));
    }

    // --- 7. El estado de la píldora ---

    @Test
    void unaGuardadaSigueGuardadaYUnaEnColaPasaALeida() throws Exception {
        Pildora guardada = pildoraConRetos();
        Pildora enCola = pildoraConRetos();
        UsuarioPildora fila = new UsuarioPildora(usuario, guardada, EstadoPildora.VISTA, 2, LocalDateTime.of(2026, 11, 1, 8, 0));
        fila.setGuardada(true);
        em.persist(fila);
        em.persist(new UsuarioPildora(usuario, enCola, EstadoPildora.EN_COLA, 0, LocalDateTime.of(2026, 11, 1, 8, 0)));
        em.flush();
        em.clear();

        enviar(usuario, UUID.randomUUID().toString(), guardada.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated());
        enviar(usuario, UUID.randomUUID().toString(), enCola.getPildoraId(), "2026-11-21T21:05:00Z")
                .andExpect(status().isCreated());
        em.flush();
        em.clear();

        UsuarioPildora g = usuarioPildoraDAO.findByUsuarioYPildora(em.find(Usuario.class, usuario.getUsuarioId()),
                guardada.getPildoraId());
        assertEquals(EstadoPildora.LEIDA, g.getEstado());
        assertTrue(g.isGuardada());
        UsuarioPildora c = usuarioPildoraDAO.findByUsuarioYPildora(em.find(Usuario.class, usuario.getUsuarioId()),
                enCola.getPildoraId());
        assertEquals(EstadoPildora.LEIDA, c.getEstado());
    }

    // --- 8. Sin inmediato, retirada, inexistente ---

    @Test
    void unaSinRetoInmediatoQuedaHecha() throws Exception {
        Pildora p = pildora();
        retoSuelto(p, "a", false);
        retoSuelto(p, "b", false);
        retoSuelto(p, "c", false);
        em.flush();
        em.clear();

        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.retoInmediato").doesNotExist())
                .andExpect(jsonPath("$.estado").value("HECHA"))
                .andExpect(jsonPath("$.retosProgramados").value(3))
                .andExpect(jsonPath("$.diasRetos[2]").value(21));
    }

    @Test
    void unaRetiradaSeGuardaPeroNoProgramaRetos() throws Exception {
        Pildora p = pildoraConRetos();
        p.setActiva(false);
        em.flush();
        em.clear();

        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.retosProgramados").value(0));
        em.flush();
        em.clear();

        assertEquals(1, filasDeLectura(p));
        assertEquals(0, filasDeRepaso(p));
    }

    @Test
    void unaPildoraQueNoExisteEsUn404() throws Exception {
        enviar(usuario, UUID.randomUUID().toString(), 99999999, "2026-11-21T21:00:00Z")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
    }

    // --- 9. Peticiones mal hechas ---

    @Test
    void unaPeticionMalHechaEsUn400ConMotivo() throws Exception {
        Pildora p = pildoraConRetos();
        em.flush();
        em.clear();

        enviar(usuario, "1-1-1-1-1", p.getPildoraId(), "2026-11-21T21:00:00Z")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        enviar(usuario, UUID.randomUUID().toString(), null, "2026-11-21T21:00:00Z")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), "ayer")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        enviar(usuario, UUID.randomUUID().toString(), p.getPildoraId(), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        assertEquals(0, filasDeLectura(p));
    }

    @Test
    void sinTokenEsUn401() throws Exception {
        mockMvc.perform(post("/api/conocimiento/lecturas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"pildoraId\":1,\"leidaUtc\":\"2026-11-21T21:00:00Z\"}"))
                .andExpect(status().isUnauthorized());
    }

    // --- datos ---

    private ResultActions enviar(Usuario quien, String clave, Integer pildoraId, String leidaUtc) throws Exception {
        StringBuilder cuerpo = new StringBuilder("{\"clave\":\"").append(clave).append("\"");
        if (pildoraId != null) cuerpo.append(",\"pildoraId\":").append(pildoraId);
        if (leidaUtc != null) cuerpo.append(",\"leidaUtc\":\"").append(leidaUtc).append("\"");
        cuerpo.append("}");
        return mockMvc.perform(post("/api/conocimiento/lecturas")
                .header("Authorization", "Bearer " + jwtUtil.generateToken(quien.getUsuarioId(), quien.getEmail()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo.toString()));
    }

    /** Una lectura de otra píldora ese mismo día que ya pagó eso. */
    private void lecturaPagada(int monedas, int xp) {
        Pildora previa = pildora();
        LecturaPildora lectura = new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), previa,
                UUID.randomUUID(), HOY, LocalDateTime.of(2026, 11, 21, 9, 0));
        lectura.setPremioMonedas(monedas);
        lectura.setPremioXp(xp);
        em.persist(lectura);
        em.flush();
    }

    private int saldo() {
        return usuarioMonedaService.consultarSaldo(usuario.getUsuarioId());
    }

    private long filasDeLectura(Pildora p) {
        return ((Number) em.createNativeQuery(
                        "SELECT COUNT(*) FROM lectura_pildora WHERE usuario_id = :u AND pildora_id = :p")
                .setParameter("u", usuario.getUsuarioId()).setParameter("p", p.getPildoraId())
                .getSingleResult()).longValue();
    }

    private long filasDeRepaso(Pildora p) {
        return ((Number) em.createNativeQuery(
                        "SELECT COUNT(*) FROM usuario_reto ur JOIN reto r ON r.reto_id = ur.reto_id"
                                + " WHERE ur.usuario_id = :u AND r.pildora_id = :p")
                .setParameter("u", usuario.getUsuarioId()).setParameter("p", p.getPildoraId())
                .getSingleResult()).longValue();
    }

    private List<Reto> retosDe(Pildora p) {
        return em.createQuery("SELECT r FROM Reto r WHERE r.pildora.pildoraId = :p", Reto.class)
                .setParameter("p", p.getPildoraId()).getResultList();
    }

    private LocalDateTime venceDe(Pildora p, String marca) {
        Reto reto = retosDe(p).stream().filter(r -> r.getCodigo().endsWith("-" + marca)).findFirst().orElseThrow();
        return usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), reto.getRetoId()).getVenceEn();
    }

    private Reto retoDe(Pildora p, boolean inmediato) {
        return retosDe(p).stream().filter(r -> r.isInmediato() == inmediato).findFirst().orElseThrow();
    }

    private Usuario nuevoUsuario(String marca) {
        Usuario u = new Usuario();
        u.setNombre("Test Lecturas");
        u.setUsername("test-lec-" + marca + "-" + System.nanoTime());
        u.setEmail("test-lec-" + marca + "-" + System.nanoTime() + "@example.com");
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
        p.setCodigo("pildora-lec-" + System.nanoTime() + "-" + contador);
        p.setTemario(ruta);
        p.setNivel(1);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    /** Con tres retos: uno inmediato y dos que no. */
    private Pildora pildoraConRetos() {
        Pildora p = pildora();
        retoSuelto(p, "inm", true);
        retoSuelto(p, "a", false);
        retoSuelto(p, "b", false);
        return p;
    }

    private Reto retoSuelto(Pildora p, String marca, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
        return reto;
    }
}
