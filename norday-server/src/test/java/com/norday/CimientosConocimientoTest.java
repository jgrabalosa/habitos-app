package com.norday;

import com.norday.conocimiento.model.AvisoConocimiento;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.EstadoPreferenciaCategoria;
import com.norday.conocimiento.model.FiltroColeccion;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoFuente;
import com.norday.conocimiento.model.UsuarioCategoriaPreferencia;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.repository.IAvisoConocimientoDAO;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRetoDAO;
import com.norday.conocimiento.repository.ITemarioDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.FusionadorConocimiento;
import com.norday.conocimiento.service.PreferenciaCategoriaService;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.ExportacionDatosService;
import com.norday.core.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los cimientos de Conocimiento (T-316, V52) contra Postgres de verdad: la
 * bandeja y su excepción del inmediato sin contestar, «te falta el reto», las
 * consultas de lecturas, respuestas, cola, biblioteca y nuevas, el aviso, el
 * reloj, los errores con motivo y la propia V52 aplicada dos veces.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CimientosConocimientoTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 21, 7, 0);
    private static final LocalDate HOY = AHORA.toLocalDate();

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private IRetoDAO retoDAO;
    @Autowired private ITemarioDAO temarioDAO;
    @Autowired private IContenidoPildoraDAO contenidoDAO;
    @Autowired private IAvisoConocimientoDAO avisoDAO;
    @Autowired private FusionadorConocimiento fusionador;
    @Autowired private UsuarioService usuarioService;
    @Autowired private ExportacionDatosService exportacionDatosService;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;
    @MockitoSpyBean private PreferenciaCategoriaService preferenciaSpy;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Usuario otro;
    private Categoria rama;
    private Temario ruta;
    private Pildora pildora;
    private int contador;

    @BeforeEach
    void prepararDatos() {
        doReturn(true).when(retos).activos();
        usuario = nuevoUsuario("a", "Europe/Madrid");
        otro = nuevoUsuario("b", "Europe/Madrid");
        String sufijo = String.valueOf(System.nanoTime());
        rama = new Categoria("RAMA_CIM_" + sufijo, "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-cim-" + sufijo, rama, "Ruta de prueba", null, 1);
        em.persist(ruta);
        pildora = pildora(ruta, 1, 1);
    }

    // --- 1. La bandeja ---

    @Test
    void laBandejaNoLlevaNuncaElInmediatoNiPildorasRetiradas() {
        Reto inmediato = reto(pildora, "inm", true, true);
        Reto normal = reto(pildora, "nor", false, true);
        UsuarioReto repasoInmediato = repaso(usuario, inmediato, AHORA.minusDays(2));
        UsuarioReto repasoNormal = repaso(usuario, normal, AHORA.minusDays(1));
        em.flush();
        int id = usuario.getUsuarioId();

        assertEquals(List.of(repasoNormal.getId()),
                usuarioRetoDAO.findVencidos(id, AHORA, 10).stream().map(UsuarioReto::getId).toList());
        assertEquals(1, usuarioRetoDAO.contarVencidos(id, AHORA));

        repasoInmediato.setRepasos(1);
        em.flush();

        assertEquals(List.of(repasoNormal.getId()),
                usuarioRetoDAO.findVencidos(id, AHORA, 10).stream().map(UsuarioReto::getId).toList());
        assertEquals(1, usuarioRetoDAO.contarVencidos(id, AHORA));
        assertEquals(1, usuarioRetoDAO.contarAtrasados(id, AHORA));
        assertEquals(0, usuarioRetoDAO.contarAtrasados(id, repasoNormal.getVenceEn()), "el justo no es atrasado");

        pildora.setActiva(false);
        em.flush();

        assertEquals(0, usuarioRetoDAO.findVencidos(id, AHORA, 10).size());
        assertEquals(0, usuarioRetoDAO.contarVencidos(id, AHORA));
    }

    // --- 2. Te falta el reto ---

    @Test
    void teFaltaElRetoVaPorOrdenDeLecturaYSeVaciaAlContestar() {
        Pildora a = pildora(ruta, 1, 2);
        Pildora b = pildora(ruta, 1, 3);
        Pildora sinInmediato = pildora(ruta, 1, 4);
        reto(a, "a", true, true);
        Reto retoB = reto(b, "b", true, true);
        reto(sinInmediato, "s", false, true);
        em.persist(new LecturaPildora(usuario, a, UUID.randomUUID(), HOY, AHORA));
        em.persist(new LecturaPildora(usuario, b, UUID.randomUUID(), HOY, AHORA.minusHours(3)));
        em.persist(new LecturaPildora(usuario, sinInmediato, UUID.randomUUID(), HOY, AHORA.minusHours(1)));
        em.flush();
        int id = usuario.getUsuarioId();

        assertEquals(List.of(b.getPildoraId(), a.getPildoraId()), lecturaDAO.findPildorasConRetoPendiente(id));

        em.persist(new RespuestaReto(usuario, retoB, UUID.randomUUID(), 0, false, HOY, AHORA));
        em.flush();

        assertEquals(List.of(a.getPildoraId()), lecturaDAO.findPildorasConRetoPendiente(id));
        assertEquals(Set.of(b.getPildoraId()), respuestaDAO.findPildorasConInmediatoContestado(id));
    }

    // --- 3. Lecturas y respuestas ---

    @Test
    void lasConsultasDeLecturasYRespuestas() {
        Pildora otra = pildora(ruta, 1, 2);
        Reto reto = reto(pildora, "r", true, true);
        UUID claveUno = UUID.randomUUID();
        LecturaPildora primera = new LecturaPildora(usuario, pildora, claveUno, HOY, AHORA);
        primera.setPremioMonedas(5);
        primera.setPremioXp(1);
        LecturaPildora segunda = new LecturaPildora(usuario, pildora, UUID.randomUUID(), HOY, AHORA.plusHours(1));
        segunda.setPremioMonedas(2);
        segunda.setPremioXp(0);
        em.persist(primera);
        em.persist(segunda);
        em.persist(new LecturaPildora(usuario, otra, UUID.randomUUID(), HOY.minusDays(1), AHORA.minusDays(1)));
        UUID claveRespuesta = UUID.randomUUID();
        RespuestaReto acierto = new RespuestaReto(usuario, reto, claveRespuesta, 1, true, HOY, AHORA);
        acierto.setPremioMonedas(5);
        acierto.setPremioXp(1);
        em.persist(acierto);
        em.persist(new RespuestaReto(usuario, reto, UUID.randomUUID(), 1, true, HOY.minusDays(2), AHORA.minusDays(2)));
        em.persist(new RespuestaReto(usuario, reto, UUID.randomUUID(), 0, false, HOY.minusDays(2), AHORA.minusDays(2)));
        em.flush();
        int id = usuario.getUsuarioId();

        assertEquals(primera.getId(), lecturaDAO.findPrimeraDe(id, pildora.getPildoraId()).getId());
        assertNull(lecturaDAO.findPrimeraDe(otro.getUsuarioId(), pildora.getPildoraId()));
        assertEquals(List.of(HOY, HOY.minusDays(1)), lecturaDAO.findDias(id));
        assertArrayEquals(new int[]{7, 1}, lecturaDAO.premiadoDelDia(id, HOY));
        assertArrayEquals(new int[]{0, 0}, lecturaDAO.premiadoDelDia(id, HOY.minusDays(5)));
        assertEquals(Map.of(pildora.getPildoraId(), HOY, otra.getPildoraId(), HOY.minusDays(1)),
                lecturaDAO.findUltimoDiaPorPildora(id));
        assertEquals(Set.of(pildora.getPildoraId(), otra.getPildoraId()), lecturaDAO.findPildorasLeidas(id));
        assertEquals(primera.getId(), lecturaDAO.findByClave(claveUno).getId());
        assertNull(lecturaDAO.findByClave(UUID.randomUUID()));

        assertEquals(List.of(HOY, HOY.minusDays(2)), respuestaDAO.findDias(id));
        assertArrayEquals(new int[]{5, 1}, respuestaDAO.premiadoDelDia(id, HOY));
        assertArrayEquals(new int[]{0, 0}, respuestaDAO.premiadoDelDia(id, HOY.minusDays(1)));
        assertEquals(2, respuestaDAO.resumenParaLogros(id, 7).aciertos());
        assertEquals(acierto.getId(), respuestaDAO.findByClave(claveRespuesta).getId());
    }

    // --- 4. Cola, biblioteca y nuevas ---

    @Test
    void laColaLaBibliotecaYLasElegiblesLeenLaLecturaYNoElEstado() {
        Pildora enCola = pildoraEnRama(1, null);
        Pildora colaYLeida = pildoraEnRama(1, null);
        Pildora soloLeida = pildoraEnRama(1, null);
        Pildora guardadaSinLeer = pildoraEnRama(1, null);
        Pildora fresca = pildoraEnRama(1, null);
        em.persist(new UsuarioPildora(usuario, enCola, EstadoPildora.EN_COLA, 0, AHORA));
        em.persist(new UsuarioPildora(usuario, colaYLeida, EstadoPildora.EN_COLA, 0, AHORA.plusMinutes(1)));
        em.persist(new LecturaPildora(usuario, colaYLeida, UUID.randomUUID(), HOY, AHORA));
        em.persist(new UsuarioPildora(usuario, soloLeida, EstadoPildora.VISTA, 0, AHORA.plusMinutes(3)));
        em.persist(new LecturaPildora(usuario, soloLeida, UUID.randomUUID(), HOY, AHORA));
        // Una lectura sin fila de estado (no debería pasar, pero la consulta no se fía de la fila).
        Pildora soloLectura = pildoraEnRama(1, null);
        em.persist(new LecturaPildora(usuario, soloLectura, UUID.randomUUID(), HOY, AHORA));
        UsuarioPildora guardada = new UsuarioPildora(usuario, guardadaSinLeer, EstadoPildora.VISTA, 0,
                AHORA.plusMinutes(2));
        guardada.setGuardada(true);
        em.persist(guardada);
        em.flush();
        em.clear();
        usuario = em.find(Usuario.class, usuario.getUsuarioId());

        assertEquals(List.of(enCola.getPildoraId()),
                usuarioPildoraDAO.findCola(usuario.getUsuarioId()).stream()
                        .map(up -> up.getPildora().getPildoraId()).toList());

        List<Integer> elegibles = pildoraDAO.findActivasElegibles(usuario, rama.getCategoriaId()).stream()
                .map(Pildora::getPildoraId).toList();
        assertTrue(elegibles.contains(fresca.getPildoraId()));
        assertFalse(elegibles.contains(enCola.getPildoraId()));
        assertFalse(elegibles.contains(colaYLeida.getPildoraId()));
        assertFalse(elegibles.contains(soloLeida.getPildoraId()));
        assertFalse(elegibles.contains(soloLectura.getPildoraId()), "leída sin fila de estado tampoco");
        assertFalse(elegibles.contains(guardadaSinLeer.getPildoraId()));

        assertEquals(Set.of(colaYLeida.getPildoraId(), soloLeida.getPildoraId()),
                biblioteca(FiltroColeccion.LEIDA));
        assertEquals(Set.of(guardadaSinLeer.getPildoraId()), biblioteca(FiltroColeccion.GUARDADA));
        assertEquals(Set.of(colaYLeida.getPildoraId(), soloLeida.getPildoraId(), guardadaSinLeer.getPildoraId()),
                biblioteca(null));
    }

    @Test
    void lasNuevasDeNivelUnoRespetanElOrdenYPonenLasSueltasAlFinal() {
        Temario segunda = new Temario("temario-cim2-" + System.nanoTime(), rama, "Otra ruta", null, 2);
        em.persist(segunda);
        em.persist(new UsuarioCategoriaPreferencia(usuario, rama, EstadoPreferenciaCategoria.QUIERE, AHORA));
        Pildora a1 = pildoraDeRuta(ruta, 1, 2, true);
        Pildora a2 = pildoraDeRuta(ruta, 1, 1, true);
        Pildora b1 = pildoraDeRuta(segunda, 1, 1, true);
        Pildora suelta = pildoraDeRuta(null, 1, 1, true);
        Pildora descartada = pildoraDeRuta(ruta, 1, 3, true);
        Pildora nivelDos = pildoraDeRuta(ruta, 2, 4, true);
        Pildora leida = pildoraDeRuta(ruta, 1, 5, true);
        Pildora retirada = pildoraDeRuta(ruta, 1, 6, false);
        for (Pildora p : List.of(a1, a2, b1, suelta, descartada, nivelDos, leida, retirada)) {
            em.persist(new PildoraCategoria(p, rama, true));
        }
        em.persist(new UsuarioPildora(usuario, descartada, EstadoPildora.DESCARTADA, 1, AHORA));
        em.persist(new LecturaPildora(usuario, leida, UUID.randomUUID(), HOY, AHORA));
        em.flush();

        assertEquals(List.of(a2.getPildoraId(), a1.getPildoraId(), b1.getPildoraId(), suelta.getPildoraId()),
                pildoraDAO.findNuevasDeNivelUno(usuario.getUsuarioId(), 10).stream()
                        .map(Pildora::getPildoraId).toList());
        assertEquals(2, pildoraDAO.findNuevasDeNivelUno(usuario.getUsuarioId(), 2).size());
        assertEquals(0, pildoraDAO.findNuevasDeNivelUno(otro.getUsuarioId(), 10).size());
    }

    // --- 5. Las demás consultas nuevas ---

    @Test
    void lasDemasConsultasNuevasSeEjecutan() {
        Pildora nivelDos = pildoraDeRuta(ruta, 2, 1, true);
        Pildora retirada = pildoraDeRuta(ruta, 1, 9, false);
        em.persist(new PildoraCategoria(pildora, rama, true));
        em.persist(new PildoraCategoria(nivelDos, rama, false));
        Reto inmediato = reto(pildora, "i", true, true);
        Reto normal = reto(pildora, "n", false, true);
        Reto apagado = reto(pildora, "x", false, false);
        Fuente fuente = new Fuente("fuente-cim-" + System.nanoTime(), TipoFuente.LIBRO, "Un libro", "Alguien");
        em.persist(fuente);
        em.persist(new PildoraFuente(pildora, fuente, 1));
        em.persist(new PildoraAutor(pildora, "Autora de prueba", 1));
        em.persist(new PildoraTarjeta(pildora, 2, "Segunda"));
        em.persist(new PildoraTarjeta(pildora, 1, "Primera"));
        UsuarioReto repaso = repaso(usuario, inmediato, AHORA);
        repaso(usuario, normal, AHORA);
        em.flush();
        int id = usuario.getUsuarioId();

        assertEquals(List.of(pildora.getPildoraId(), nivelDos.getPildoraId()),
                pildoraDAO.findActivasDeRuta(ruta.getTemarioId()).stream().map(Pildora::getPildoraId).toList());
        assertFalse(pildoraDAO.findActivasDeRuta(ruta.getTemarioId()).stream()
                .anyMatch(p -> p.getPildoraId() == retirada.getPildoraId()));
        assertTrue(pildoraDAO.findActivasConRuta().stream().anyMatch(p -> p.getPildoraId() == pildora.getPildoraId()));
        assertEquals(List.of(pildora.getPildoraId()),
                pildoraDAO.findPrincipales(List.of(pildora.getPildoraId(), nivelDos.getPildoraId())).stream()
                        .map(pc -> pc.getPildora().getPildoraId()).toList());
        assertTrue(pildoraDAO.findPrincipales(List.of()).isEmpty());

        assertEquals(inmediato.getRetoId(), retoDAO.findById(inmediato.getRetoId()).getRetoId());
        assertNull(retoDAO.findById(-1));
        assertEquals(List.of(inmediato.getRetoId(), normal.getRetoId()),
                retoDAO.findActivosDePildora(pildora.getPildoraId()).stream().map(Reto::getRetoId).toList());
        assertEquals(inmediato.getRetoId(), retoDAO.findInmediatoActivo(pildora.getPildoraId()).getRetoId());
        assertTrue(retoDAO.findPildorasConInmediatoActivo().contains(pildora.getPildoraId()));
        assertNotEquals(apagado.getRetoId(), inmediato.getRetoId());

        assertEquals(ruta.getTemarioId(), temarioDAO.findById(ruta.getTemarioId()).getTemarioId());
        assertNull(temarioDAO.findById(-1));
        assertTrue(temarioDAO.findActivos(null).stream().anyMatch(t -> t.getTemarioId() == ruta.getTemarioId()));
        assertEquals(List.of(ruta.getTemarioId()),
                temarioDAO.findActivos(rama.getCategoriaId()).stream().map(Temario::getTemarioId).toList());
        assertTrue(temarioDAO.findActivos(-1).isEmpty());

        assertEquals(List.of("Primera", "Segunda"),
                contenidoDAO.findTarjetas(pildora.getPildoraId()).stream().map(PildoraTarjeta::getTexto).toList());
        assertEquals(List.of("Un libro"),
                contenidoDAO.findFuentes(pildora.getPildoraId()).stream().map(f -> f.getFuente().getTitulo()).toList());
        assertEquals(List.of("Autora de prueba"),
                contenidoDAO.findAutores(pildora.getPildoraId()).stream().map(PildoraAutor::getNombre).toList());

        assertEquals(repaso.getId(), usuarioRetoDAO.findByUsuarioYReto(id, inmediato.getRetoId()).getId());
        assertNull(usuarioRetoDAO.findByUsuarioYReto(id, apagado.getRetoId()));
        assertEquals(Set.of(inmediato.getRetoId(), normal.getRetoId()),
                usuarioRetoDAO.findRetosProgramados(id, pildora.getPildoraId()));
        assertEquals(1, usuarioRetoDAO.contarNoInmediatos(id, pildora.getPildoraId()));
    }

    // --- 6. El aviso ---

    @Test
    @SuppressWarnings("unchecked")
    void elAvisoSeGuardaSeExportaSeFusionaYSeBorra() {
        int id = usuario.getUsuarioId();
        assertNull(avisoDAO.findByUsuario(id));

        AvisoConocimiento aviso = new AvisoConocimiento(usuario);
        aviso.setHora(LocalTime.of(9, 30));
        aviso.setActivo(false);
        avisoDAO.save(aviso);
        em.flush();
        em.clear();

        AvisoConocimiento releido = avisoDAO.findByUsuario(id);
        assertEquals(LocalTime.of(9, 30), releido.getHora());
        assertFalse(releido.isActivo());
        assertNull(releido.getUltimoAviso());

        Map<String, Object> conocimiento = (Map<String, Object>)
                exportacionDatosService.exportar(id).get("conocimiento");
        Map<String, Object> exportado = (Map<String, Object>) conocimiento.get("aviso");
        assertEquals("09:30", exportado.get("hora"));
        assertEquals(false, exportado.get("activo"));

        // Juntar: otro (invitado) tiene aviso, usuario (la cuenta) lo tiene también: gana el de la cuenta.
        // Y un tercero sin aviso en la cuenta: lo recibe.
        Usuario cuentaSinAviso = nuevoUsuario("c", "Europe/Madrid");
        AvisoConocimiento delInvitado = new AvisoConocimiento(em.find(Usuario.class, otro.getUsuarioId()));
        delInvitado.setHora(LocalTime.of(7, 15));
        avisoDAO.save(delInvitado);
        em.flush();
        em.clear();

        fusionador.fusionar(em.find(Usuario.class, otro.getUsuarioId()), em.find(Usuario.class, id));
        em.flush();
        em.clear();
        assertEquals(LocalTime.of(9, 30), avisoDAO.findByUsuario(id).getHora(), "se queda el de la cuenta");

        fusionador.fusionar(em.find(Usuario.class, id), em.find(Usuario.class, cuentaSinAviso.getUsuarioId()));
        em.flush();
        em.clear();
        assertEquals(LocalTime.of(9, 30), avisoDAO.findByUsuario(cuentaSinAviso.getUsuarioId()).getHora());
        assertNull(avisoDAO.findByUsuario(id));

        usuarioService.eliminarCuenta(cuentaSinAviso.getUsuarioId());
        em.flush();
        em.clear();
        assertEquals("0", texto("SELECT count(*) FROM aviso_conocimiento WHERE usuario_id = "
                + cuentaSinAviso.getUsuarioId()));
    }

    // --- 7. El reloj ---

    @Test
    void elRelojDaElDiaDeCadaUsuarioEnSuZona() {
        Usuario mexico = nuevoUsuario("mx", "America/Mexico_City");
        doReturn(Instant.parse("2026-11-21T23:30:00Z")).when(reloj).ahora();

        assertEquals(LocalDate.of(2026, 11, 22), reloj.hoyDe(usuario));
        assertEquals(LocalDate.of(2026, 11, 21), reloj.hoyDe(mexico));
        assertEquals(LocalDateTime.of(2026, 11, 21, 23, 0),
                reloj.inicioDeDiaUtc(LocalDate.of(2026, 11, 22), usuario));
        assertEquals(LocalDateTime.of(2026, 11, 21, 23, 30), reloj.ahoraUtc());
    }

    // --- 8. Los errores ---

    @Test
    void unaListaVaciaEsUn400ConMotivo() throws Exception {
        preferencias("[]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.mensaje").isString());
    }

    @Test
    void unCuerpoMalFormadoEsUn400ConMotivoYTextoPropio() throws Exception {
        preferencias("{no")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"))
                .andExpect(jsonPath("$.mensaje").value("La petición no tiene el formato esperado."));
    }

    @Test
    void unFalloDeLaBaseDeDatosEsUn503NuncaUn400() throws Exception {
        doThrow(new DataAccessResourceFailureException("caída de prueba"))
                .when(preferenciaSpy).actualizarPreferencias(any(), any());

        preferencias("[]")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.motivo").value("TEMPORAL"));
    }

    @Test
    void unErrorDeProgramacionEsUn500NuncaUn400() throws Exception {
        doThrow(new IllegalStateException("fallo de prueba"))
                .when(preferenciaSpy).actualizarPreferencias(any(), any());

        preferencias("[]")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.motivo").value("TEMPORAL"));
    }

    @Test
    void unaPildoraQueNoExisteEsUn404ConMotivo() throws Exception {
        mockMvc.perform(post("/api/conocimiento/pildoras/99999999/descartar")
                        .header("Authorization", "Bearer " + token(usuario)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
    }

    // --- 9. La V52 ---

    @Test
    void laV52SeAplicaDosVeces() throws Exception {
        Pildora otra = pildora(ruta, 1, 2);
        em.flush();
        sql("ALTER TABLE usuario_pildora DROP COLUMN guardada");
        sql("DROP TABLE aviso_conocimiento");
        // Hibernate pone un CHECK con los valores del enum; en las bases de Flyway no está (V38).
        sql("ALTER TABLE usuario_pildora DROP CONSTRAINT IF EXISTS usuario_pildora_estado_check");
        sql("INSERT INTO usuario_pildora (usuario_id, pildora_id, estado, num_descartes, fecha_ultima_interaccion)"
                + " VALUES (" + id() + ", " + pildora.getPildoraId() + ", 'GUARDADA', 0, now()),"
                + " (" + id() + ", " + otra.getPildoraId() + ", 'VISTA', 0, now())");
        String v52 = new ClassPathResource("db/migration/V52__conocimiento_guardada_y_aviso.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (int i = 0; i < 2; i++) {
            em.unwrap(Session.class).doWork(c -> {
                try (var st = c.createStatement()) {
                    st.execute(v52);
                }
            });
        }
        // Con SQL y no con los DAO: tras el DDL, Postgres rechaza las sentencias que la
        // conexión ya tenía preparadas («cached plan must not change result type»).
        assertEquals("VISTA true", texto("SELECT estado || ' ' || guardada FROM usuario_pildora WHERE pildora_id = "
                + pildora.getPildoraId()));
        assertEquals("VISTA false", texto("SELECT estado || ' ' || guardada FROM usuario_pildora WHERE pildora_id = "
                + otra.getPildoraId()));
        sql("INSERT INTO aviso_conocimiento (usuario_id) VALUES (" + id() + ")");
        assertEquals("true 20:00:00", texto("SELECT activo || ' ' || hora FROM aviso_conocimiento WHERE usuario_id = "
                + id()));
    }

    // --- datos ---

    private ResultActions preferencias(String cuerpo) throws Exception {
        return mockMvc.perform(put("/api/conocimiento/preferencias")
                .header("Authorization", "Bearer " + token(usuario))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private String token(Usuario u) {
        return jwtUtil.generateToken(u.getUsuarioId(), u.getEmail());
    }

    private Set<Integer> biblioteca(FiltroColeccion filtro) {
        return usuarioPildoraDAO.findParaColeccion(usuario, null, filtro).stream()
                .map(up -> up.getPildora().getPildoraId())
                .collect(java.util.stream.Collectors.toSet());
    }

    private int id() {
        return usuario.getUsuarioId();
    }

    private void sql(String sentencia) {
        em.createNativeQuery(sentencia).executeUpdate();
    }

    private String texto(String consulta) {
        return em.createNativeQuery(consulta).getSingleResult().toString();
    }

    private Usuario nuevoUsuario(String marca, String zona) {
        Usuario u = new Usuario();
        u.setNombre("Test Cimientos");
        u.setUsername("test-cim-" + marca + "-" + System.nanoTime());
        u.setEmail("test-cim-" + marca + "-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria(zona);
        em.persist(u);
        return u;
    }

    private Pildora pildora(Temario deRuta, int nivel, int orden) {
        return pildoraDeRuta(deRuta, nivel, orden, true);
    }

    private Pildora pildoraDeRuta(Temario deRuta, int nivel, int orden, boolean activa) {
        contador++;
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, activa, AHORA);
        p.setCodigo("pildora-cim-" + System.nanoTime() + "-" + contador);
        p.setTemario(deRuta);
        p.setNivel(nivel);
        p.setOrdenTemario(orden);
        em.persist(p);
        return p;
    }

    /** Una píldora de nivel dado en la rama de prueba (rama principal) y sin ruta. */
    private Pildora pildoraEnRama(int nivel, Temario deRuta) {
        Pildora p = pildoraDeRuta(deRuta, nivel, 1, true);
        em.persist(new PildoraCategoria(p, rama, true));
        return p;
    }

    private Reto reto(Pildora deLaPildora, String marca, boolean inmediato, boolean activo) {
        Reto reto = new Reto(deLaPildora.getCodigo() + "-" + marca, deLaPildora,
                "¿Cuál es la respuesta de prueba?", List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        reto.setActivo(activo);
        em.persist(reto);
        return reto;
    }

    private UsuarioReto repaso(Usuario quien, Reto reto, LocalDateTime venceEn) {
        UsuarioReto repaso = new UsuarioReto(quien, reto, venceEn);
        em.persist(repaso);
        return repaso;
    }
}
