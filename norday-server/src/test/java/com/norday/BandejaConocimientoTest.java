package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.BandejaService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La bandeja y contestar un reto (T-318) por HTTP contra Postgres de verdad.
 *
 * «Ahora» es el 21-nov-2026 a las 21:30Z: las 22:30 en Madrid, día 21. El
 * día 22 empieza en Madrid a las 23:00Z del 21.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BandejaConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");
    private static final Instant MANANA_8H = Instant.parse("2026-11-22T07:00:00Z");
    private static final LocalDateTime INICIO_HOY = LocalDateTime.of(2026, 11, 20, 23, 0);
    private static final LocalDateTime INICIO_MANANA = LocalDateTime.of(2026, 11, 21, 23, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private BandejaService bandejaService;
    @Autowired private UsuarioMonedaService usuarioMonedaService;
    @Autowired private MascotaService mascotaService;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        ponerAhora(AHORA);
        doReturn(true).when(retos).activos();
        usuario = nuevoUsuario();
        String sufijo = String.valueOf(System.nanoTime());
        Categoria rama = new Categoria("RAMA_BAN_" + sufijo, "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-ban-" + sufijo, rama, "Ruta de prueba", null, 1);
        em.persist(ruta);
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        em.flush();
        em.clear();
    }

    // --- 1. Qué sale y cuándo ---

    @Test
    void laBandejaEnseñaLosRetosCuandoVencenYNuncaElInmediatoNiLaCorrecta() throws Exception {
        Pildora p = pildora();
        Reto inmediato = reto(p, "inm", true, 3);
        Reto a = reto(p, "a", false, 3);
        Reto b = reto(p, "b", false, 3);
        em.flush();
        em.clear();

        leer(p, "2026-11-21T21:29:00Z");
        em.flush();
        em.clear();

        pedirBandeja()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limite").value(8))
                .andExpect(jsonPath("$.pendientes").value(0))
                .andExpect(jsonPath("$.retos").isEmpty());

        ponerAhora(MANANA_8H);
        pedirBandeja()
                .andExpect(jsonPath("$.pendientes").value(1))
                .andExpect(jsonPath("$.atrasados").value(0))
                .andExpect(jsonPath("$.faltan").value(0))
                .andExpect(jsonPath("$.retos.length()").value(1))
                .andExpect(jsonPath("$.retos[0].id").value(a.getRetoId()))
                .andExpect(jsonPath("$.retos[0].opciones.length()").value(3))
                .andExpect(jsonPath("$.retos[0].pildora.id").value(p.getPildoraId()))
                .andExpect(jsonPath("$.retos[0].pildora.titulo").value(p.getTitulo()))
                .andExpect(jsonPath("$.retos[0].leidaEl").value("2026-11-21"))
                .andExpect(jsonPath("$.retos[0].indiceCorrecta").doesNotExist())
                .andExpect(content().string(not(containsString("Porque sí"))));

        ponerAhora(Instant.parse("2026-11-28T07:00:00Z"));
        pedirBandeja()
                .andExpect(jsonPath("$.pendientes").value(2))
                .andExpect(jsonPath("$.atrasados").value(1))
                .andExpect(jsonPath("$.retos.length()").value(2))
                .andExpect(jsonPath("$.retos[0].id").value(a.getRetoId()))
                .andExpect(jsonPath("$.retos[1].id").value(b.getRetoId()))
                .andExpect(jsonPath("$.retos[?(@.id==" + inmediato.getRetoId() + ")]").isEmpty());
    }

    // --- 2. El inmediato ---

    @Test
    void elInmediatoSeContestaUnaVezPagaYNoVuelve() throws Exception {
        Pildora p = pildora();
        Reto inmediato = reto(p, "inm", true, 3);
        reto(p, "a", false, 3);
        Pildora q = pildora();
        Reto otroInmediato = reto(q, "inm", true, 3);
        em.flush();
        em.clear();
        leer(p, "2026-11-21T21:29:00Z");
        leer(q, "2026-11-21T21:28:00Z");
        em.flush();
        em.clear();
        int saldoAntes = saldo();

        contestar(inmediato.getRetoId(), UUID.randomUUID().toString(), 0)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acierto").value(false))
                .andExpect(jsonPath("$.correcta").value(1))
                .andExpect(jsonPath("$.explicacion").value("Porque sí."))
                .andExpect(jsonPath("$.premio.monedas").value(2))
                .andExpect(jsonPath("$.premio.xp").value(0))
                .andExpect(jsonPath("$.vuelveEnDias").value(nullValue()))
                .andExpect(content().string(containsString("\"vuelveEnDias\":null")))
                .andExpect(jsonPath("$.pildoraHecha").value(true));
        em.flush();
        em.clear();

        UsuarioReto repaso = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), inmediato.getRetoId());
        assertEquals(1, repaso.getRepasos());
        assertEquals(1, repaso.getFallos());
        assertEquals(0, repaso.getEstabilidad());
        assertEquals(LocalDateTime.of(2026, 11, 21, 21, 29), repaso.getVenceEn());
        assertEquals(saldoAntes + 2, saldo());

        ponerAhora(Instant.parse("2026-12-21T21:30:00Z"));
        pedirBandeja().andExpect(jsonPath("$.retos[?(@.id==" + inmediato.getRetoId() + ")]").isEmpty());
        ponerAhora(AHORA);

        contestar(inmediato.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("RETO_NO_PENDIENTE"));
        em.flush();
        em.clear();
        assertEquals(1, respuestas());
        assertEquals(saldoAntes + 2, saldo());

        contestar(otroInmediato.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acierto").value(true))
                .andExpect(jsonPath("$.premio.monedas").value(5))
                .andExpect(jsonPath("$.premio.xp").value(1));
    }

    // --- 3. Días y no horas ---

    @Test
    void losDiasEntreRepasosSonDelUsuarioYNoHoras() throws Exception {
        Pildora p = pildora();
        Reto a = reto(p, "a", false, 3);
        // Leído el 20: vence al empezar el 21 en Madrid.
        repaso(a, LocalDateTime.of(2026, 11, 20, 23, 0));
        em.flush();
        em.clear();

        contestar(a.getRetoId(), UUID.randomUUID().toString(), 0)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acierto").value(false))
                .andExpect(jsonPath("$.vuelveEnDias").value(1));
        em.flush();
        em.clear();
        UsuarioReto tras = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), a.getRetoId());
        assertEquals(0.212, tras.getEstabilidad(), 0.0001);
        assertEquals(LocalDateTime.of(2026, 11, 21, 23, 0), tras.getVenceEn());
        em.clear();

        // De las 22:30 a las 8:00 no son 24 horas, pero sí otro día.
        ponerAhora(MANANA_8H);
        contestar(a.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acierto").value(true))
                .andExpect(jsonPath("$.vuelveEnDias").value(2));
        em.flush();
        em.clear();
        assertEquals(1.886788,
                usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), a.getRetoId()).getEstabilidad(), 0.0001);
    }

    // --- 4. El reintento ---

    @Test
    void elMismoEnvioOtraVezDevuelveElMismoCuerpoSinPagarNiRepasarDeNuevo() throws Exception {
        Pildora p = pildora();
        Reto inmediato = reto(p, "inm", true, 3);
        Reto a = reto(p, "a", false, 3);
        repaso(a, INICIO_HOY);
        em.flush();
        em.clear();
        leer(p, "2026-11-21T21:29:00Z");
        em.flush();
        em.clear();

        for (Reto reto : List.of(a, inmediato)) {
            String clave = UUID.randomUUID().toString();
            int saldoAntes = saldo();
            MvcResult primero = contestar(reto.getRetoId(), clave, 1).andExpect(status().isCreated()).andReturn();
            em.flush();
            em.clear();
            UsuarioReto repaso = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), reto.getRetoId());
            LocalDateTime vence = repaso.getVenceEn();
            int repasos = repaso.getRepasos();
            double estabilidad = repaso.getEstabilidad();
            long filas = respuestas();
            int saldoTras = saldo();
            assertTrue(saldoTras > saldoAntes);
            em.clear();

            MvcResult segundo = contestar(reto.getRetoId(), clave, 1).andExpect(status().isOk()).andReturn();
            em.flush();
            em.clear();

            assertEquals(primero.getResponse().getContentAsString(), segundo.getResponse().getContentAsString());
            assertEquals(filas, respuestas());
            assertEquals(saldoTras, saldo());
            UsuarioReto despues = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), reto.getRetoId());
            assertEquals(vence, despues.getVenceEn());
            assertEquals(repasos, despues.getRepasos());
            assertEquals(estabilidad, despues.getEstabilidad());

            contestar(reto.getRetoId(), clave, 0)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.motivo").value("CLAVE_REUTILIZADA"));
        }
    }

    // --- 5. No se puede contestar ---

    @Test
    void unRetoQueNoHaVencidoOQueElUsuarioNoTieneEsUn409SinFilaNiMonedas() throws Exception {
        Pildora p = pildora();
        Reto futuro = reto(p, "a", false, 3);
        Reto ajeno = reto(p, "b", false, 3);
        repaso(futuro, INICIO_MANANA);
        em.flush();
        em.clear();
        int saldoAntes = saldo();

        for (Reto reto : List.of(futuro, ajeno)) {
            contestar(reto.getRetoId(), UUID.randomUUID().toString(), 1)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.motivo").value("RETO_NO_PENDIENTE"));
        }
        em.flush();
        em.clear();
        assertEquals(0, respuestas());
        assertEquals(saldoAntes, saldo());
    }

    @Test
    void unaOpcionFueraDeLaListaEsUn400YUnRetoRetiradoUn404() throws Exception {
        Pildora p = pildora();
        Reto dos = reto(p, "a", false, 2);
        Reto retirado = reto(p, "b", false, 3);
        repaso(dos, INICIO_HOY);
        repaso(retirado, INICIO_HOY);
        retirado.setActivo(false);
        em.flush();
        em.clear();

        contestar(dos.getRetoId(), UUID.randomUUID().toString(), 2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("OPCION_INVALIDA"));
        contestar(dos.getRetoId(), UUID.randomUUID().toString(), -1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("OPCION_INVALIDA"));
        contestar(dos.getRetoId(), UUID.randomUUID().toString(), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("OPCION_INVALIDA"));
        contestar(retirado.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
        contestar(dos.getRetoId(), "no-es-una-clave", 1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        em.flush();
        em.clear();
        assertEquals(0, respuestas());
    }

    // --- 6. La ausencia ---

    @Test
    void conDiecinueveVencidosSalenLosOchoMasAntiguosYElRestoSeReparteDesdeManana() throws Exception {
        List<UsuarioReto> repasos = vencidos(19);
        for (UsuarioReto r : repasos) {
            r.setEstabilidad(5);
            r.setDificultad(4);
            r.setRepasos(2);
        }
        usoDeSobra();
        em.flush();
        List<Integer> retoIds = repasos.stream().map(r -> r.getReto().getRetoId()).toList();
        em.clear();

        ResultActions respuesta = pedirBandeja()
                .andExpect(jsonPath("$.retos.length()").value(8))
                .andExpect(jsonPath("$.pendientes").value(8))
                .andExpect(jsonPath("$.atrasados").value(8))
                .andExpect(jsonPath("$.faltan").value(4));
        for (int i = 0; i < 8; i++) {
            respuesta.andExpect(jsonPath("$.retos[" + i + "].id").value(retoIds.get(i)));
        }
        em.flush();
        em.clear();

        List<LocalDateTime> tras = vencimientos(retoIds);
        for (int i = 0; i < 19; i++) {
            LocalDateTime esperado = i < 8 ? LocalDateTime.of(2026, 10, 22, 0, 0).plusHours(i)
                    : i < 16 ? INICIO_MANANA : INICIO_MANANA.plusDays(1);
            assertEquals(esperado, tras.get(i), "el reto " + i);
            UsuarioReto r = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), retoIds.get(i));
            assertEquals(5, r.getEstabilidad());
            assertEquals(4, r.getDificultad());
            assertEquals(2, r.getRepasos());
        }

        pedirBandeja().andExpect(jsonPath("$.retos.length()").value(8));
        em.flush();
        em.clear();
        assertEquals(tras, vencimientos(retoIds));
    }

    @Test
    void conOchoJustosNoSeMueveNinguno() throws Exception {
        List<Integer> retoIds = vencidos(8).stream().map(r -> r.getReto().getRetoId()).toList();
        em.flush();
        em.clear();
        List<LocalDateTime> antes = vencimientos(retoIds);

        pedirBandeja().andExpect(jsonPath("$.retos.length()").value(8));
        em.flush();
        em.clear();

        assertEquals(antes, vencimientos(retoIds));
    }

    // --- 7. El estado ---

    @Test
    void elEstadoCuentaAtrasadosYNoLosDeHoyYNoEscribe() {
        Pildora p = pildora();
        for (int i = 0; i < 5; i++) {
            repaso(reto(p, "h" + i, false, 3), INICIO_HOY);
        }
        usoDeSobra();
        em.flush();
        em.clear();
        assertEstado(5, 0, 0);

        List<UsuarioReto> atrasados = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            atrasados.add(repaso(reto(p, "t" + i, false, 3), INICIO_HOY.minusDays(1).plusMinutes(i)));
        }
        // Se prueba de menos a más: 4, 5, 6 y 13 atrasados.
        int[] cuantos = {4, 5, 6, 13};
        int[] faltan = {0, 1, 2, 4};
        for (int paso = 0; paso < cuantos.length; paso++) {
            for (int i = 0; i < atrasados.size(); i++) {
                atrasados.get(i).setVenceEn(i < cuantos[paso]
                        ? INICIO_HOY.minusDays(1).plusMinutes(i) : INICIO_MANANA.plusDays(3));
            }
            em.flush();
            int atrasadosEsperados = Math.min(cuantos[paso], 8);
            int pendientes = Math.min(5 + cuantos[paso], 8);
            assertEstado(pendientes, atrasadosEsperados, faltan[paso]);
        }
        assertEquals(LocalDateTime.of(2026, 11, 19, 23, 0).plusMinutes(12),
                usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), atrasados.get(12).getReto().getRetoId())
                        .getVenceEn(), "estado no reparte ni mueve nada");
    }

    @Test
    void contestarUnoBajaLosQueFaltan() throws Exception {
        Pildora p = pildora();
        List<Reto> retos = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Reto reto = reto(p, "t" + i, false, 3);
            repaso(reto, INICIO_HOY.minusDays(1).plusMinutes(i));
            retos.add(reto);
        }
        usoDeSobra();
        em.flush();
        em.clear();
        assertEquals(1, bandejaService.estado(usuario).faltan());

        contestar(retos.get(0).getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pendientes").value(4))
                .andExpect(jsonPath("$.faltan").value(0))
                .andExpect(jsonPath("$.vuelveEnDias").isNumber());
    }

    // --- 8. Leída antes de que hubiera inmediato ---

    @Test
    void unaLeidaAntesDeTenerInmediatoSePuedeContestarYQuedaHecha() throws Exception {
        Pildora p = pildora();
        reto(p, "a", false, 3);
        em.flush();
        em.clear();
        leer(p, "2026-11-21T20:00:00Z");
        em.flush();
        em.clear();
        Pildora recargada = em.find(Pildora.class, p.getPildoraId());
        Reto inmediato = reto(recargada, "inm", true, 3);
        em.flush();
        em.clear();
        assertNull(usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), inmediato.getRetoId()));

        contestar(inmediato.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acierto").value(true))
                .andExpect(jsonPath("$.vuelveEnDias").value(nullValue()))
                .andExpect(jsonPath("$.pildoraHecha").value(true));
    }

    // --- 9. El freno desde la segunda píldora nueva del día (T-342) ---

    @Test
    void conTresDiasDeUsoElFrenoNoActuaAunqueHayaEstrenadoHoy() {
        atrasados(6);
        usoEn(2, 1, 0);
        em.flush();
        em.clear();

        assertEstado(6, 6, 0);
    }

    @Test
    void sinNingunaEstrenadaHoyNoFrenaPeroLosAtrasadosSiguenContando() {
        atrasados(6);
        usoEn(4, 3, 2, 1);
        em.flush();
        em.clear();

        assertEstado(6, 6, 0);
    }

    @Test
    void conCuatroDiasYUnaEstrenadaHoyFrena() {
        atrasados(6);
        usoDeSobra();
        em.flush();
        em.clear();

        assertEstado(6, 6, 2);
    }

    @Test
    void unaRelecturaHoyNoGastaLaPrimeraDelDia() {
        atrasados(6);
        usoEn(3, 2, 1);
        Pildora deAyer = pildora();
        lecturaGuardada(deAyer, 1);
        lecturaGuardada(deAyer, 0);
        em.flush();
        em.clear();

        assertEstado(6, 6, 0);
    }

    @Test
    void elHoyDelFrenoEsElDelUsuarioYNoElDeMadrid() {
        // En Auckland ya es 22 (10:30); en Madrid, 21.
        em.find(Usuario.class, usuario.getUsuarioId()).setZonaHoraria("Pacific/Auckland");
        usuario.setZonaHoraria("Pacific/Auckland");
        atrasados(6);
        for (int dia = 18; dia <= 21; dia++) {
            lecturaGuardadaEl(pildora(), LocalDate.of(2026, 11, dia));
        }
        em.flush();
        em.clear();
        assertEstado(6, 6, 0);

        lecturaGuardadaEl(pildora(), LocalDate.of(2026, 11, 22));
        em.flush();
        em.clear();
        assertEstado(6, 6, 2);
    }

    // --- 10. La lectura es el primer repaso (T-342) ---

    @Test
    void laPrimeraRespuestaCuentaLosDiasDesdeLaLectura() throws Exception {
        int[] desde = {1, 7, 21};
        int[] acierta = {7, 21, 33};
        List<Reto> aciertos = new ArrayList<>();
        List<Reto> fallos = new ArrayList<>();
        for (int d : desde) {
            for (List<Reto> destino : List.of(aciertos, fallos)) {
                Pildora p = pildora();
                Reto reto = reto(p, "r", false, 3);
                repaso(reto, INICIO_HOY);
                lecturaGuardada(p, d);
                destino.add(reto);
            }
        }
        em.flush();
        em.clear();

        for (int i = 0; i < desde.length; i++) {
            contestar(aciertos.get(i).getRetoId(), UUID.randomUUID().toString(), 1)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.acierto").value(true))
                    .andExpect(jsonPath("$.vuelveEnDias").value(acierta[i]));
            contestar(fallos.get(i).getRetoId(), UUID.randomUUID().toString(), 0)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.acierto").value(false))
                    .andExpect(jsonPath("$.vuelveEnDias").value(1));
        }
        em.flush();
        em.clear();
        assertEquals(21.4114,
                usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), aciertos.get(1).getRetoId())
                        .getEstabilidad(), 0.001, "acertar a los 7 días de leerla");
    }

    @Test
    void acertarASieteDiasDeLeerlaNoLoTraeDeVueltaALosDos() throws Exception {
        Pildora p = pildora();
        Reto reto = reto(p, "r", false, 3);
        repaso(reto, INICIO_HOY);
        lecturaGuardada(p, 7);
        em.flush();
        em.clear();

        contestar(reto.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vuelveEnDias").value(21));
        em.flush();
        em.clear();
        assertEquals(21.4114,
                usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), reto.getRetoId()).getEstabilidad(), 0.001);
    }

    @Test
    void releidaElDia6YAcertadaElSieteCuentaDesdeLaRelectura() throws Exception {
        Pildora p = pildora();
        Reto reto = reto(p, "r", false, 3);
        repaso(reto, INICIO_HOY);
        lecturaGuardada(p, 7);
        lecturaGuardada(p, 1);
        em.flush();
        em.clear();

        contestar(reto.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vuelveEnDias").value(7));
    }

    @Test
    void leidaPorHttpCuentaDesdeSuDia() throws Exception {
        Pildora p = pildora();
        Reto reto = reto(p, "r", false, 3);
        em.flush();
        em.clear();
        ponerAhora(Instant.parse("2026-11-14T21:30:00Z"));
        leer(p, "2026-11-14T21:29:00Z");
        em.flush();
        em.clear();
        // La lectura creó su repaso; se le hace vencer ya: la lectura quedó el 14, hace 7 días.
        UsuarioReto creado = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), reto.getRetoId());
        assertNotNull(creado);
        creado.setVenceEn(INICIO_HOY);
        em.flush();
        em.clear();
        ponerAhora(AHORA);

        contestar(reto.getRetoId(), UUID.randomUUID().toString(), 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vuelveEnDias").value(21));
    }

    // --- datos ---

    /** n retos vencidos antes de hoy, de una píldora aparte. */
    private void atrasados(int n) {
        Pildora p = pildora();
        for (int i = 0; i < n; i++) {
            repaso(reto(p, "t" + i, false, 3), INICIO_HOY.minusDays(1).plusMinutes(i));
        }
    }

    private void assertEstado(int pendientes, int atrasados, int faltan) {
        BandejaService.Estado estado = bandejaService.estado(usuario);
        assertEquals(pendientes, estado.pendientes(), "pendientes");
        assertEquals(atrasados, estado.atrasados(), "atrasados");
        assertEquals(faltan, estado.faltan(), "faltan");
    }

    /** n repasos no inmediatos vencidos hace un mes, el primero el más antiguo. */
    private List<UsuarioReto> vencidos(int n) {
        Pildora p = pildora();
        List<UsuarioReto> repasos = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            repasos.add(repaso(reto(p, "v" + i, false, 3), LocalDateTime.of(2026, 10, 22, 0, 0).plusHours(i)));
        }
        em.flush();
        return repasos;
    }

    /**
     * Lo que hace falta para que el freno actúe: cuatro píldoras aparte, sin
     * retos, leídas por primera vez hace 3 días, hace 2, ayer y hoy.
     */
    private void usoDeSobra() {
        usoEn(3, 2, 1, 0);
    }

    /** Una píldora sin retos, estrenada en cada uno de esos «hace n días» (el día 21 es hoy). */
    private void usoEn(int... haceDias) {
        for (int hace : haceDias) {
            lecturaGuardada(pildora(), hace);
        }
    }

    private void lecturaGuardada(Pildora p, int haceDias) {
        lecturaGuardadaEl(p, LocalDate.of(2026, 11, 21).minusDays(haceDias));
    }

    private void lecturaGuardadaEl(Pildora p, LocalDate dia) {
        em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), p, UUID.randomUUID(), dia,
                dia.atTime(12, 0)));
    }

    private List<LocalDateTime> vencimientos(List<Integer> retoIds) {
        return retoIds.stream()
                .map(id -> usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(), id).getVenceEn())
                .toList();
    }

    private void ponerAhora(Instant instante) {
        doReturn(instante).when(reloj).ahora();
    }

    private ResultActions pedirBandeja() throws Exception {
        return mockMvc.perform(get("/api/conocimiento/bandeja").header("Authorization", token()));
    }

    private ResultActions contestar(int retoId, String clave, Integer opcion) throws Exception {
        StringBuilder cuerpo = new StringBuilder("{\"clave\":\"").append(clave).append("\"");
        if (opcion != null) cuerpo.append(",\"opcion\":").append(opcion);
        cuerpo.append("}");
        return mockMvc.perform(post("/api/conocimiento/retos/" + retoId + "/respuestas")
                .header("Authorization", token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo.toString()));
    }

    private void leer(Pildora p, String leidaUtc) throws Exception {
        mockMvc.perform(post("/api/conocimiento/lecturas")
                        .header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"pildoraId\":" + p.getPildoraId()
                                + ",\"leidaUtc\":\"" + leidaUtc + "\"}"))
                .andExpect(status().isCreated());
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
    }

    private int saldo() {
        return usuarioMonedaService.consultarSaldo(usuario.getUsuarioId());
    }

    private long respuestas() {
        return em.createQuery("SELECT COUNT(r) FROM RespuestaReto r WHERE r.usuario.usuarioId = :u", Long.class)
                .setParameter("u", usuario.getUsuarioId()).getSingleResult();
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Bandeja");
        u.setUsername("test-ban-" + System.nanoTime());
        u.setEmail("test-ban-" + System.nanoTime() + "@example.com");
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
        p.setCodigo("pildora-ban-" + System.nanoTime() + "-" + contador);
        p.setTemario(ruta);
        p.setNivel(1);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    private Reto reto(Pildora p, String marca, boolean inmediato, int opciones) {
        Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera").subList(0, opciones), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
        return reto;
    }

    private UsuarioReto repaso(Reto reto, LocalDateTime venceEn) {
        UsuarioReto repaso = new UsuarioReto(em.find(Usuario.class, usuario.getUsuarioId()), reto, venceEn);
        em.persist(repaso);
        return repaso;
    }
}
