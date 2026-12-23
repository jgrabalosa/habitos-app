package com.norday.conocimiento;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO.ResumenRespuestas;
import com.norday.conocimiento.service.LogrosConocimientoService;
import com.norday.conocimiento.service.PildorasHechasService;
import com.norday.conocimiento.service.PildorasHechasService.Progreso;
import com.norday.conocimiento.service.RachaService;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.gamificacion.service.LogroService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.norday.conocimiento.config.LogrosConocimientoInitializer.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Cuándo da cada logro de Norday Conocimiento. Los DAOs y los servicios de
 * cuenta están simulados: aquí van los umbrales y las reglas.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LogrosConocimientoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 21);

    @Mock private LogroService logroService;
    @Mock private RachaService rachaService;
    @Mock private PildorasHechasService hechasService;
    @Mock private IRespuestaRetoDAO respuestaDAO;
    @Mock private ILecturaPildoraDAO lecturaDAO;
    @Mock private IPildoraDAO pildoraDAO;
    @Mock private RelojConocimiento reloj;
    @Mock private InterruptorRetos retos;

    private LogrosConocimientoService servicio;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        servicio = new LogrosConocimientoService();
        ReflectionTestUtils.setField(servicio, "logroService", logroService);
        ReflectionTestUtils.setField(servicio, "rachaService", rachaService);
        ReflectionTestUtils.setField(servicio, "hechasService", hechasService);
        ReflectionTestUtils.setField(servicio, "respuestaDAO", respuestaDAO);
        ReflectionTestUtils.setField(servicio, "pildoraDAO", pildoraDAO);
        ReflectionTestUtils.setField(servicio, "lecturaDAO", lecturaDAO);
        ReflectionTestUtils.setField(servicio, "reloj", reloj);
        ReflectionTestUtils.setField(servicio, "retos", retos);
        when(retos.activos()).thenReturn(true);
        usuario = new Usuario();
        usuario.setUsuarioId(7);
        when(reloj.hoyDe(usuario)).thenReturn(HOY);
        // Lo mínimo: una píldora leída, sin hacer, sin aciertos, racha de 1.
        progreso(Set.of(1), Set.of());
        conDias(seguidos(1));
        respuestas(0, 0, 0, 0, 0);
        when(pildoraDAO.findActivasConRuta()).thenReturn(List.of());
        when(pildoraDAO.findPrincipales(anyCollection())).thenReturn(List.of());
    }

    private void progreso(Set<Integer> leidas, Set<Integer> hechas) {
        when(hechasService.progreso(7)).thenReturn(new Progreso(leidas, hechas));
    }

    private void respuestas(long aciertos, long repasos, long delFallo, long recordados, long aLaPrimera) {
        when(respuestaDAO.resumenParaLogros(7, 7))
                .thenReturn(new ResumenRespuestas(aciertos, repasos, delFallo, recordados, aLaPrimera));
    }

    private void conDias(Set<LocalDate> dias) {
        when(rachaService.dias(7)).thenReturn(dias);
    }

    /** {@code cuantos} días seguidos que acaban hoy. */
    private static Set<LocalDate> seguidos(int cuantos) {
        return IntStream.range(0, cuantos).mapToObj(HOY::minusDays).collect(Collectors.toSet());
    }

    /** Uno de cada dos días: con un hueco siempre por medio. */
    private static Set<LocalDate> alternos(int cuantos) {
        return IntStream.range(0, cuantos).mapToObj(i -> HOY.minusDays(2L * i)).collect(Collectors.toSet());
    }

    private static Set<Integer> ids(int cuantas) {
        return IntStream.rangeClosed(1, cuantas).boxed().collect(Collectors.toSet());
    }

    /** Lo que se pide otorgar a quien aún no tiene nada. */
    private Set<String> evaluar() {
        return evaluar(Set.of());
    }

    private Set<String> evaluar(Set<String> yaTiene) {
        clearInvocations(logroService);
        servicio.evaluar(usuario, yaTiene);
        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(logroService, atLeast(0)).otorgarSiNoTiene(eq(usuario), codigo.capture());
        return new HashSet<>(codigo.getAllValues());
    }

    private void daSolo(String codigo, Runnable justoAntes, Runnable alLlegar) {
        justoAntes.run();
        assertFalse(evaluar().contains(codigo), codigo + " antes de tiempo");
        alLlegar.run();
        assertTrue(evaluar().contains(codigo), codigo + " al llegar");
    }

    // --- Inicio ---

    @Test
    void loMinimo_daSoloLaPrimeraPildora() {
        assertEquals(Set.of(PRIMERA_PILDORA), evaluar());
    }

    @Test
    void sinNadaLeido_noDaNada() {
        progreso(Set.of(), Set.of());
        conDias(Set.of());
        assertEquals(Set.of(), evaluar());
    }

    @Test
    void primerAcierto_conElInmediato_noDaElDeRepaso() {
        respuestas(1, 0, 0, 0, 0);
        assertEquals(Set.of(PRIMERA_PILDORA, PRIMER_ACIERTO), evaluar());
        respuestas(2, 1, 0, 0, 0);
        assertEquals(Set.of(PRIMERA_PILDORA, PRIMER_ACIERTO, PRIMER_REPASO), evaluar());
    }

    // --- Aciertos y memoria ---

    @Test
    void aciertos_enCadaEscalon() {
        for (int n : ACIERTOS) {
            daSolo(aciertos(n), () -> respuestas(n - 1, 0, 0, 0, 0), () -> respuestas(n, 0, 0, 0, 0));
        }
    }

    @Test
    void memoria_cuentaRetosRecordados_noAciertos() {
        respuestas(500, 500, 0, 9, 0);
        assertFalse(evaluar().contains(memoria(10)));
        for (int n : MEMORIA) {
            daSolo(memoria(n), () -> respuestas(500, 500, 0, n - 1, 0), () -> respuestas(500, 500, 0, n, 0));
        }
    }

    @Test
    void unaSemanaDespues_soloALaPrimera() {
        daSolo(PRIMERA_A_7_DIAS, () -> respuestas(5, 5, 0, 5, 0), () -> respuestas(5, 5, 0, 5, 1));
    }

    @Test
    void delFallo_alAcertarUnoQueFallo() {
        daSolo(DEL_FALLO, () -> respuestas(5, 5, 0, 0, 0), () -> respuestas(5, 5, 1, 0, 0));
    }

    // --- Constancia ---

    @Test
    void racha_enCadaEscalon() {
        for (int n : RACHAS) {
            daSolo(racha(n), () -> conDias(seguidos(n - 1)), () -> conDias(seguidos(n)));
        }
    }

    @Test
    void rachaSeMideConLaMejor_noConLaDeHoy() {
        // Los siete días acabaron hace un mes: hoy la racha es 0, pero se da.
        conDias(seguidos(7).stream().map(d -> d.minusDays(30)).collect(Collectors.toSet()));
        assertTrue(evaluar().contains(racha(7)));
    }

    @Test
    void unDiaSalvadoPorElProtector_noCortaLaRacha() {
        Set<LocalDate> dias = new HashSet<>(seguidos(8));
        dias.remove(HOY.minusDays(3));
        conDias(dias);
        assertTrue(evaluar().contains(racha(7)));
    }

    @Test
    void diasDistintos_aunqueNuncaSeanSeguidos() {
        for (int n : DIAS) {
            daSolo(dias(n), () -> conDias(alternos(n - 1)), () -> conDias(alternos(n)));
        }
        assertFalse(evaluar().contains(racha(7)));
    }

    @Test
    void losDiasPosterioresAHoy_noCuentan() {
        Set<LocalDate> dias = alternos(14);
        dias.add(HOY.plusDays(1));
        conDias(dias);
        assertFalse(evaluar().contains(dias(15)));
    }

    @Test
    void deVuelta_conTresDiasEnterosFuera_noConDos() {
        daSolo(DE_VUELTA, () -> conDias(Set.of(HOY, HOY.minusDays(3))), () -> conDias(Set.of(HOY, HOY.minusDays(4))));
    }

    // --- Píldoras, niveles y rutas ---

    @Test
    void pildoras_enCadaEscalon_soloLasHechas() {
        for (int n : PILDORAS) {
            daSolo(pildoras(n), () -> progreso(ids(n), ids(n - 1)), () -> progreso(ids(n), ids(n)));
        }
    }

    @Test
    void nivelCompleto_conUnaODosPildorasNoSalta() {
        for (int n = 1; n <= 2; n++) {
            when(pildoraDAO.findActivasConRuta()).thenReturn(ruta(5, 1, 1, n));
            progreso(ids(n), ids(n));
            assertFalse(evaluar().contains(NIVEL_COMPLETO), "nivel de " + n);
        }
    }

    @Test
    void nivelCompleto_con3De3Si_con3De4No() {
        when(pildoraDAO.findActivasConRuta()).thenReturn(ruta(5, 1, 1, 3));
        progreso(ids(3), ids(3));
        assertTrue(evaluar().contains(NIVEL_COMPLETO));
        when(pildoraDAO.findActivasConRuta()).thenReturn(ruta(5, 1, 1, 4));
        assertFalse(evaluar().contains(NIVEL_COMPLETO));
    }

    @Test
    void nivelCompleto_noCuentaLasHechasDeOtraRuta() {
        when(pildoraDAO.findActivasConRuta()).thenReturn(ruta(5, 1, 1, 3));
        progreso(Set.of(9), Set.of(9));
        assertFalse(evaluar().contains(NIVEL_COMPLETO));
    }

    @Test
    void rutaCompleta_conTodosSusNiveles_yAlMenosCinco() {
        // Cuatro de nivel 1 y una de nivel 2.
        List<Pildora> cinco = new ArrayList<>(ruta(5, 1, 1, 4));
        cinco.addAll(ruta(5, 2, 5, 1));
        when(pildoraDAO.findActivasConRuta()).thenReturn(cinco);
        daSolo(rutas(1), () -> progreso(ids(4), ids(4)), () -> progreso(ids(5), ids(5)));

        when(pildoraDAO.findActivasConRuta()).thenReturn(ruta(5, 1, 1, 4));
        assertFalse(evaluar().contains(rutas(1)), "una ruta de cuatro no cuenta");
    }

    @Test
    void tresRutas_con3Completas_noCon2() {
        List<Pildora> todas = new ArrayList<>(ruta(1, 1, 1, 5));
        todas.addAll(ruta(2, 1, 6, 5));
        todas.addAll(ruta(3, 1, 11, 5));
        when(pildoraDAO.findActivasConRuta()).thenReturn(todas);
        daSolo(rutas(3), () -> progreso(ids(14), ids(14)), () -> progreso(ids(15), ids(15)));
    }

    // --- Variedad y exploración ---

    @Test
    void tresRamas_con3Distintas_noCon2_ySoloLasHechas() {
        progreso(ids(10), ids(9));
        when(pildoraDAO.findPrincipales(anyCollection())).thenAnswer(inv -> {
            Collection<Integer> pedidas = inv.getArgument(0);
            assertEquals(9, pedidas.size(), "solo se miran las hechas");
            return principales(10, 10, 20, 20);
        });
        assertFalse(evaluar().contains(TRES_RAMAS));
        doReturn(principales(10, 20, 30, 30)).when(pildoraDAO).findPrincipales(anyCollection());
        assertTrue(evaluar().contains(TRES_RAMAS));
    }

    @Test
    void relectura_alLeerlaOtroDia() {
        daSolo(RELECTURA, () -> when(lecturaDAO.haReleidoOtroDia(7)).thenReturn(false),
                () -> when(lecturaDAO.haReleidoOtroDia(7)).thenReturn(true));
    }

    // --- Consultas ---

    @Test
    void loQueYaTiene_niSeOtorgaNiSePregunta() {
        Set<String> todos = todos();
        assertEquals(26, todos.size());
        assertEquals(Set.of(), evaluar(todos));
        verifyNoInteractions(hechasService, respuestaDAO, rachaService, lecturaDAO, pildoraDAO);
    }

    @Test
    void siSoloFaltaUnoDeRespuestas_soloSeMiranLasRespuestas() {
        Set<String> casiTodos = todos();
        casiTodos.remove(memoria(40));
        respuestas(900, 900, 9, 40, 9);
        assertEquals(Set.of(memoria(40)), evaluar(casiTodos));
        verifyNoInteractions(hechasService, rachaService, lecturaDAO, pildoraDAO);
    }

    private static Set<String> todos() {
        Set<String> todos = new HashSet<>(Set.of(PRIMERA_PILDORA, PRIMER_ACIERTO, PRIMER_REPASO, DE_VUELTA,
                PRIMERA_A_7_DIAS, DEL_FALLO, NIVEL_COMPLETO, TRES_RAMAS, RELECTURA));
        for (int n : MEMORIA) todos.add(memoria(n));
        for (int n : ACIERTOS) todos.add(aciertos(n));
        for (int n : RACHAS) todos.add(racha(n));
        for (int n : DIAS) todos.add(dias(n));
        for (int n : PILDORAS) todos.add(pildoras(n));
        for (int n : RUTAS) todos.add(rutas(n));
        return todos;
    }

    /** {@code cuantas} píldoras de un nivel de la ruta, con ids seguidos desde {@code desde}. */
    private static List<Pildora> ruta(int temarioId, int nivel, int desde, int cuantas) {
        Temario ruta = new Temario();
        ruta.setTemarioId(temarioId);
        List<Pildora> pildoras = new ArrayList<>();
        for (int id = desde; id < desde + cuantas; id++) {
            Pildora p = new Pildora();
            p.setPildoraId(id);
            p.setNivel(nivel);
            p.setTemario(ruta);
            pildoras.add(p);
        }
        return pildoras;
    }

    /** Una principal por ramas dadas: la rama de cada píldora, en orden. */
    private static List<PildoraCategoria> principales(int... ramas) {
        List<PildoraCategoria> lista = new ArrayList<>();
        for (int rama : ramas) {
            Categoria categoria = new Categoria();
            categoria.setCategoriaId(rama);
            lista.add(new PildoraCategoria(new Pildora(), categoria, true));
        }
        return lista;
    }
}
