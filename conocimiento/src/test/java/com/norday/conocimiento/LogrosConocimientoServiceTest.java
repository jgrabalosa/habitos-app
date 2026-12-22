package com.norday.conocimiento;

import com.norday.conocimiento.model.CalculoRacha.Racha;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.service.LogrosConocimientoService;
import com.norday.conocimiento.service.PildorasHechasService;
import com.norday.conocimiento.service.PildorasHechasService.Progreso;
import com.norday.conocimiento.service.RachaService;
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.norday.conocimiento.config.LogrosConocimientoInitializer.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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

    @Mock private LogroService logroService;
    @Mock private RachaService rachaService;
    @Mock private PildorasHechasService hechasService;
    @Mock private IRespuestaRetoDAO respuestaDAO;
    @Mock private IPildoraDAO pildoraDAO;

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
        usuario = new Usuario();
        usuario.setUsuarioId(7);
        // Lo mínimo: una píldora leída, sin hacer, sin aciertos, racha de 1.
        progreso(Set.of(1), Set.of());
        mejorRacha(1);
        when(respuestaDAO.contarAciertos(7)).thenReturn(0L);
        when(pildoraDAO.findActivasConRuta()).thenReturn(List.of());
        when(pildoraDAO.findPrincipales(anyCollection())).thenReturn(List.of());
    }

    private void progreso(Set<Integer> leidas, Set<Integer> hechas) {
        when(hechasService.progreso(7)).thenReturn(new Progreso(leidas, hechas));
    }

    private void mejorRacha(int mejor) {
        when(rachaService.de(usuario)).thenReturn(new Racha(mejor, true, 0, false, mejor));
    }

    private static Set<Integer> ids(int cuantas) {
        return IntStream.rangeClosed(1, cuantas).boxed().collect(Collectors.toSet());
    }

    /** Los códigos que se han pedido otorgar, en orden. */
    private List<String> otorgados() {
        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(logroService, atLeast(0)).otorgarSiNoTiene(eq(usuario), codigo.capture());
        return codigo.getAllValues();
    }

    private Set<String> evaluar() {
        servicio.evaluar(usuario);
        return new HashSet<>(otorgados());
    }

    @Test
    void loMinimo_daSoloLaPrimeraPildora() {
        assertEquals(Set.of(PRIMERA_PILDORA), evaluar());
    }

    @Test
    void sinNadaLeido_noDaNada() {
        progreso(Set.of(), Set.of());
        mejorRacha(0);
        assertEquals(Set.of(), evaluar());
    }

    @Test
    void primerAcierto_conUno_noConCero() {
        assertFalse(evaluar().contains(PRIMER_ACIERTO));
        when(respuestaDAO.contarAciertos(7)).thenReturn(1L);
        assertTrue(evaluar().contains(PRIMER_ACIERTO));
    }

    @Test
    void cincuentaAciertos_con50_noCon49() {
        when(respuestaDAO.contarAciertos(7)).thenReturn(49L);
        assertFalse(evaluar().contains(ACIERTOS_50));
        when(respuestaDAO.contarAciertos(7)).thenReturn(50L);
        assertTrue(evaluar().contains(ACIERTOS_50));
    }

    @Test
    void rachaTres_conMejor3_noConMejor2() {
        mejorRacha(2);
        assertFalse(evaluar().contains(RACHA_3));
        mejorRacha(3);
        Set<String> dados = evaluar();
        assertTrue(dados.contains(RACHA_3));
        assertFalse(dados.contains(RACHA_7));
    }

    @Test
    void rachaSiete_conMejor7_noConMejor6() {
        mejorRacha(6);
        assertFalse(evaluar().contains(RACHA_7));
        mejorRacha(7);
        Set<String> dados = evaluar();
        assertTrue(dados.contains(RACHA_7));
        assertFalse(dados.contains(RACHA_30));
    }

    @Test
    void rachaTreinta_conMejor30_noConMejor29() {
        mejorRacha(29);
        assertFalse(evaluar().contains(RACHA_30));
        mejorRacha(30);
        assertTrue(evaluar().contains(RACHA_30));
    }

    @Test
    void rachaSeMideConLaMejor_noConLaDeHoy() {
        // Hoy no cuenta (racha de 0), pero la mejor fue de 7: se da.
        when(rachaService.de(usuario)).thenReturn(new Racha(0, false, 0, false, 7));
        assertTrue(evaluar().contains(RACHA_7));
    }

    @Test
    void diezPildoras_con10Hechas_noCon9() {
        progreso(ids(9), ids(9));
        assertFalse(evaluar().contains(PILDORAS_10));
        progreso(ids(10), ids(10));
        assertTrue(evaluar().contains(PILDORAS_10));
    }

    @Test
    void unaLeidaSinHacer_noCuentaParaDiezNiParaTresRamas() {
        // 10 leídas, 9 hechas: la décima tiene el reto pendiente.
        progreso(ids(10), ids(9));
        when(pildoraDAO.findPrincipales(anyCollection())).thenAnswer(inv -> {
            Collection<Integer> pedidas = inv.getArgument(0);
            assertEquals(9, pedidas.size(), "solo se miran las hechas");
            return principales(1, 2);
        });
        Set<String> dados = evaluar();
        assertFalse(dados.contains(PILDORAS_10));
        assertFalse(dados.contains(TRES_RAMAS));
        assertTrue(dados.contains(PRIMERA_PILDORA));
    }

    @Test
    void tresRamas_con3Distintas_noCon2() {
        progreso(ids(4), ids(4));
        when(pildoraDAO.findPrincipales(anyCollection())).thenReturn(principales(10, 10, 20, 20));
        assertFalse(evaluar().contains(TRES_RAMAS));
        when(pildoraDAO.findPrincipales(anyCollection())).thenReturn(principales(10, 20, 30, 30));
        assertTrue(evaluar().contains(TRES_RAMAS));
    }

    @Test
    void nivelCompleto_con2De2Si_con2De3No() {
        Temario ruta = new Temario();
        ruta.setTemarioId(5);
        List<Pildora> pildoras = new ArrayList<>(List.of(pildora(1, 1, ruta), pildora(2, 1, ruta)));
        when(pildoraDAO.findActivasConRuta()).thenReturn(pildoras);
        progreso(Set.of(1, 2), Set.of(1, 2));
        assertTrue(evaluar().contains(NIVEL_COMPLETO));

        reset(logroService);
        pildoras.add(pildora(3, 1, ruta));
        assertFalse(evaluar().contains(NIVEL_COMPLETO));
    }

    @Test
    void nivelCompleto_noCuentaLasHechasDeOtraRuta() {
        Temario ruta = new Temario();
        ruta.setTemarioId(5);
        when(pildoraDAO.findActivasConRuta()).thenReturn(List.of(pildora(1, 1, ruta), pildora(2, 1, ruta)));
        progreso(Set.of(9), Set.of(9));
        assertFalse(evaluar().contains(NIVEL_COMPLETO));
    }

    private static Pildora pildora(int id, int nivel, Temario temario) {
        Pildora p = new Pildora();
        p.setPildoraId(id);
        p.setNivel(nivel);
        p.setTemario(temario);
        return p;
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
