package com.norday.habitos;

import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.model.Categoria;
import com.norday.habitos.model.Frecuencia;
import com.norday.habitos.model.Habito;
import com.norday.habitos.model.ParametrosRitmo;
import com.norday.habitos.model.CalculoRitmo.RitmoLeido;
import com.norday.habitos.model.Tendencia;
import com.norday.habitos.model.Registro;
import com.norday.habitos.model.Ritmo;
import com.norday.habitos.model.dto.HabitoDetalleDTO;
import com.norday.core.repository.ICategoriaDAO;
import com.norday.habitos.repository.IHabitoDAO;
import com.norday.habitos.repository.IHabitoObjetivoDAO;
import com.norday.habitos.repository.IRegistroDAO;
import com.norday.habitos.repository.IRitmoDAO;
import com.norday.habitos.service.HabitoService;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.habitos.service.LogrosHabitosService;
import com.norday.habitos.service.ObjetivoService;
import com.norday.habitos.service.DiaUsuario;
import com.norday.habitos.service.RitmoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class HabitoServiceTest {

    private static final ZoneId ZONA = ZoneId.of("Europe/Madrid");
    private static final LocalDate HOY = LocalDate.now(ZONA);

    @Mock
    private com.norday.core.service.TextosService textosService;

    @Mock
    private IHabitoDAO habitoDAO;

    @Mock
    private IRegistroDAO registroDAO;

    @Mock
    private IRitmoDAO ritmoDAO;

    @Mock
    private LogrosHabitosService logrosHabitosService;

    @Mock
    private DiaUsuario diaUsuario;

    @Mock
    private RitmoService ritmoService;

    @Mock
    private ZonaUsuarioService zonaUsuarioService;

    @Mock
    private ICategoriaDAO categoriaDAO;

    @Mock
    private ObjetivoService objetivoService;

    @Mock
    private IHabitoObjetivoDAO objetivoDAO;

    @Mock
    private com.norday.core.repository.IUsuarioDAO usuarioDAO;

    @InjectMocks
    private HabitoService habitoService;

    private Usuario usuario;
    private Habito existente;

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        usuario.setUsuarioId(1);

        existente = new Habito();
        existente.setHabitoId(20);
        existente.setNombre("Gym");
        existente.setFrecuencia(Frecuencia.DIARIO);
        existente.setMeta(1);
        existente.setPropietario(usuario);
        // Bloquear devuelve el hábito releído; aquí, el mismo.
        lenient().when(habitoDAO.bloquear(20)).thenReturn(existente);
        lenient().when(usuarioDAO.bloquear(1)).thenReturn(true);
    }

    @Test
    void bloquear_primeroAlUsuarioYDespuesAlHabito_yDevuelveElReleido() {
        Habito releido = habitoService.bloquear(existente);

        assertSame(existente, releido);
        org.mockito.InOrder orden = inOrder(usuarioDAO, habitoDAO);
        orden.verify(usuarioDAO).bloquear(1);
        orden.verify(habitoDAO).bloquear(20);
    }

    @Test
    void bloquear_sinUsuarioOSinHabito_es404() {
        when(usuarioDAO.bloquear(1)).thenReturn(false);
        assertThrows(com.norday.core.exception.RecursoNoEncontradoException.class,
                () -> habitoService.bloquear(existente));
        verify(habitoDAO, never()).bloquear(anyInt());

        when(usuarioDAO.bloquear(1)).thenReturn(true);
        when(habitoDAO.bloquear(20)).thenReturn(null);
        assertThrows(com.norday.core.exception.RecursoNoEncontradoException.class,
                () -> habitoService.bloquear(existente));
    }

    @Test
    void actualizar_alCambiarElObjetivo_anclaElRitmoAntesDeGuardar() {
        Habito habitoEditado = habito(20, Frecuencia.DIARIO, 3);
        when(habitoDAO.findById(20)).thenReturn(existente);
        when(diaUsuario.hoyDe(existente)).thenReturn(HOY);

        habitoService.actualizar(habitoEditado, null);

        // Antes de guardar: el ritmo hay que calcularlo con el hábito como estaba.
        InOrder orden = inOrder(ritmoService, habitoDAO);
        orden.verify(ritmoService).anclarAntesDeCambiar(existente, HOY);
        orden.verify(habitoDAO).update(habitoEditado);
    }

    @Test
    void actualizar_alCambiarLaFrecuencia_anclaElRitmoAntesDeGuardar() {
        Habito habitoEditado = habito(20, Frecuencia.SEMANAL, 1);
        when(habitoDAO.findById(20)).thenReturn(existente);
        when(diaUsuario.hoyDe(existente)).thenReturn(HOY);

        habitoService.actualizar(habitoEditado, null);

        InOrder orden = inOrder(ritmoService, habitoDAO);
        // Diario a semanal, sin registros esta semana: el semanal empieza el
        // lunes, y el ritmo se ancla ahí para juzgar la semana entera con la
        // regla nueva.
        orden.verify(ritmoService).anclarAntesDeCambiar(existente, HOY.with(DayOfWeek.MONDAY));
        orden.verify(habitoDAO).update(habitoEditado);
    }

    @Test
    void actualizar_sinCambiarFrecuenciaNiObjetivo_noTocaElRitmo() {
        Habito habitoEditado = habito(20, Frecuencia.DIARIO, 1);
        habitoEditado.setNombre("Gym renombrado");
        when(habitoDAO.findById(20)).thenReturn(existente);

        habitoService.actualizar(habitoEditado, null);

        verifyNoInteractions(ritmoService);
        verify(habitoDAO).update(habitoEditado);
    }

    // ── esDiaCompleto ────────────────────────────────────────────────────
    // Solo cuentan los DIARIO: "hecho" = completadosPeriodo >= meta. Los
    // SEMANAL se ignoran, porque no tienen un dia en el que toquen y uno a
    // medias bloqueaba el animo de la mascota los siete dias de la semana.

    private Habito habito(int id, Frecuencia frecuencia, int meta) {
        Habito h = new Habito();
        h.setHabitoId(id);
        h.setNombre("H" + id);
        h.setFrecuencia(frecuencia);
        h.setMeta(meta);
        h.setPropietario(usuario);
        return h;
    }

    /** Deja al habito con `completados` registros dentro de su periodo actual. */
    private void conCompletados(Habito h, int completados) {
        LocalDate[] periodo = h.getFrecuencia().rangoPeriodoActual(ZONA);
        List<Registro> registros = new ArrayList<>();
        for (int i = 0; i < completados; i++) {
            registros.add(new Registro(h, true, null, periodo[0]));
        }
        when(registroDAO.findByHabitoAndRango(h, periodo[0], periodo[1])).thenReturn(registros);
    }

    @Test
    void sinHabitosActivosNoHayDiaCompleto_noHabiaNadaQueCumplir() {
        when(habitoDAO.findActivos(usuario)).thenReturn(List.of());

        assertFalse(habitoService.esDiaCompleto(usuario));
    }

    @Test
    void conTodosLosHabitosDiariosEnSuMetaElDiaEstaCompleto() {
        Habito madrugar = habito(1, Frecuencia.DIARIO, 2);
        Habito leer = habito(2, Frecuencia.DIARIO, 1);
        when(habitoDAO.findActivos(usuario)).thenReturn(List.of(madrugar, leer));
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(ZONA);
        conCompletados(madrugar, 2);
        conCompletados(leer, 1);

        assertTrue(habitoService.esDiaCompleto(usuario));
    }

    @Test
    void unSemanalAMediasNoBloqueaElDia_siLosDiariosEstanHechos() {
        Habito diario = habito(1, Frecuencia.DIARIO, 2);
        Habito semanal = habito(2, Frecuencia.SEMANAL, 3); // va 1 de 3 esta semana
        when(habitoDAO.findActivos(usuario)).thenReturn(List.of(diario, semanal));
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(ZONA);
        conCompletados(diario, 2);

        assertTrue(habitoService.esDiaCompleto(usuario));
        // Ni siquiera se le pregunta al semanal: no entra en el calculo.
        verify(registroDAO, never()).findByHabitoAndRango(eq(semanal), any(), any());
    }

    @Test
    void soloConSemanales_elDiaEstaCompleto_hoyNoHabiaNadaQueCumplir() {
        Habito semanal = habito(2, Frecuencia.SEMANAL, 3);
        Habito otroSemanal = habito(3, Frecuencia.SEMANAL, 1);
        when(habitoDAO.findActivos(usuario)).thenReturn(List.of(semanal, otroSemanal));
        // El dia de hoy hace falta para saber con que objetivo se juzga.
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(ZONA);
        // Sin ninguno completado y sin mirar registros: la lista de diarios
        // queda vacia y eso ya es dia cumplido.

        assertTrue(habitoService.esDiaCompleto(usuario));
    }

    @Test
    void siUnHabitoDiarioSeQuedaCortoElDiaNoEstaCompleto() {
        Habito diario = habito(1, Frecuencia.DIARIO, 2);
        when(habitoDAO.findActivos(usuario)).thenReturn(List.of(diario));
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(ZONA);
        conCompletados(diario, 1); // le falta uno

        assertFalse(habitoService.esDiaCompleto(usuario));
    }

    @Test
    void pasarseDeLaMetaSigueContandoComoHecho() {
        Habito diario = habito(1, Frecuencia.DIARIO, 2);
        when(habitoDAO.findActivos(usuario)).thenReturn(List.of(diario));
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(ZONA);
        conCompletados(diario, 5);

        assertTrue(habitoService.esDiaCompleto(usuario));
    }

    // ── categoría del hábito ─────────────────────────────────────────────
    // Solo valen las globales y las del propio usuario. Una ajena responde
    // igual que una inexistente, 404, y no se guarda nada.

    private Categoria categoria(int id, boolean esGlobal, Usuario creador) {
        Categoria c = new Categoria();
        c.setCategoriaId(id);
        c.setEsGlobal(esGlobal);
        c.setCreador(creador);
        return c;
    }

    private Usuario otroUsuario() {
        Usuario otro = new Usuario();
        otro.setUsuarioId(2);
        return otro;
    }

    @Test
    void crearHabito_conCategoriaDeOtroUsuario_lanza404YNoGuarda() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        when(categoriaDAO.findById(7)).thenReturn(categoria(7, false, otroUsuario()));

        assertThrows(RecursoNoEncontradoException.class, () -> habitoService.crearHabito(nuevo, 7));
        verify(habitoDAO, never()).save(any());
    }

    @Test
    void crearHabito_conCienYa_lanza409YNoGuarda() {
        when(habitoDAO.findByPropietario(usuario)).thenReturn(java.util.Collections.nCopies(100, existente));

        assertThrows(com.norday.core.exception.ConflictoException.class,
                () -> habitoService.crearHabito(habito(0, Frecuencia.DIARIO, 1), null));
        verify(habitoDAO, never()).save(any());
    }

    @Test
    void crearHabito_conNoventaYNueve_entra() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        when(habitoDAO.findByPropietario(usuario)).thenReturn(java.util.Collections.nCopies(99, existente));
        when(diaUsuario.zonaDe(nuevo)).thenReturn(ZONA);

        habitoService.crearHabito(nuevo, null);

        verify(habitoDAO).save(nuevo);
    }

    @Test
    void crearHabito_conCategoriaInexistente_lanza404YNoGuarda() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        when(categoriaDAO.findById(99)).thenReturn(null);

        assertThrows(RecursoNoEncontradoException.class, () -> habitoService.crearHabito(nuevo, 99));
        verify(habitoDAO, never()).save(any());
    }

    @Test
    void actualizar_conCategoriaDeOtroUsuario_lanza404YNoActualiza() {
        Habito habitoEditado = habito(20, Frecuencia.DIARIO, 1);
        when(habitoDAO.findById(20)).thenReturn(existente);
        when(categoriaDAO.findById(7)).thenReturn(categoria(7, false, otroUsuario()));

        assertThrows(RecursoNoEncontradoException.class, () -> habitoService.actualizar(habitoEditado, 7));
        verify(habitoDAO, never()).update(any());
    }

    @Test
    void crearHabito_conCategoriaGlobal_laAsigna() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        Categoria global = categoria(3, true, null);
        when(categoriaDAO.findById(3)).thenReturn(global);
        when(diaUsuario.zonaDe(nuevo)).thenReturn(ZONA);

        habitoService.crearHabito(nuevo, 3);

        assertSame(global, nuevo.getTipo());
        verify(habitoDAO).save(nuevo);
    }

    @Test
    void crearHabito_conCategoriaPropia_laAsigna() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        Categoria propia = categoria(4, false, usuario);
        when(categoriaDAO.findById(4)).thenReturn(propia);
        when(diaUsuario.zonaDe(nuevo)).thenReturn(ZONA);

        habitoService.crearHabito(nuevo, 4);

        assertSame(propia, nuevo.getTipo());
        verify(habitoDAO).save(nuevo);
    }

    @Test
    void crearHabito_sinCategoria_guardaSinConsultarCategorias() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        when(diaUsuario.zonaDe(nuevo)).thenReturn(ZONA);

        habitoService.crearHabito(nuevo, null);

        assertNull(nuevo.getTipo());
        verify(categoriaDAO, never()).findById(anyInt());
        verify(habitoDAO).save(nuevo);
    }

    @Test
    void crearHabito_guardaSuRitmoEnElValorDePartidaDesdeHoy() {
        Habito nuevo = habito(0, Frecuencia.DIARIO, 1);
        when(diaUsuario.zonaDe(nuevo)).thenReturn(ZONA);

        habitoService.crearHabito(nuevo, null);

        ArgumentCaptor<Ritmo> guardado = ArgumentCaptor.forClass(Ritmo.class);
        verify(ritmoDAO).save(guardado.capture());
        assertSame(nuevo, guardado.getValue().getHabito());
        assertEquals(ParametrosRitmo.VALOR_INICIAL, guardado.getValue().getValor());
        assertEquals(HOY, guardado.getValue().getDesde());
    }

    @Test
    void obtenerDetalle_llevaElNivelYLaTendenciaDelRitmo() {
        when(habitoDAO.findById(20)).thenReturn(existente);
        when(diaUsuario.zonaDe(existente)).thenReturn(ZONA);
        when(registroDAO.findByHabito(existente)).thenReturn(new ArrayList<>());
        when(registroDAO.findByHabitoAndRango(eq(existente), any(), any()))
                .thenReturn(new ArrayList<>());
        when(ritmoService.ritmoLeido(existente, HOY)).thenReturn(new RitmoLeido(0.85, 0.70));

        HabitoDetalleDTO dto = habitoService.obtenerDetalle(20, YearMonth.now(ZONA));

        assertEquals(4, dto.getRitmoNivel());
        assertEquals(Tendencia.SUBE, dto.getRitmoTendencia());
        // El ritmo se pide para el "hoy" del usuario, una sola vez.
        verify(ritmoService, times(1)).ritmoLeido(existente, HOY);
        // La racha se retiró (T-150): los dos campos siguen saliendo, a 0,
        // para la APK 1.0.0, que los pinta.
        assertEquals(0, dto.getRachaActual());
        assertEquals(0, dto.getRachaMaxima());
    }
}
