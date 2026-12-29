package com.norday.conocimiento;

import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.CumplimientoDiarioConocimiento;
import com.norday.conocimiento.service.RachaService;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.gamificacion.model.AvanceDeHoy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static com.norday.gamificacion.model.AvanceDeHoy.AUSENTE;
import static com.norday.gamificacion.model.AvanceDeHoy.SIN_EMPEZAR;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Cómo va hoy el usuario en Norday Conocimiento, para el ánimo de Nori. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CumplimientoDiarioConocimientoTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate VIERNES = LocalDate.of(2026, 10, 9);
    /** Viernes 9-oct-2026, 00:30 en Madrid: todavía jueves en UTC. */
    private static final Instant AHORA = Instant.parse("2026-10-08T22:30:00Z");

    @Mock private IUsuarioDAO usuarioDAO;
    @Mock private IUsuarioRetoDAO usuarioRetoDAO;
    @Mock private RachaService rachaService;
    @Mock private RelojConocimiento reloj;
    @Mock private InterruptorRetos retos;
    @Mock private ZonaUsuarioService zonaUsuarioService;

    private CumplimientoDiarioConocimiento cumplimiento;
    private Usuario usuario;
    private Instant ahora = AHORA;

    @BeforeEach
    void setUp() {
        cumplimiento = new CumplimientoDiarioConocimiento();
        ReflectionTestUtils.setField(cumplimiento, "usuarioDAO", usuarioDAO);
        ReflectionTestUtils.setField(cumplimiento, "usuarioRetoDAO", usuarioRetoDAO);
        ReflectionTestUtils.setField(cumplimiento, "rachaService", rachaService);
        ReflectionTestUtils.setField(cumplimiento, "reloj", reloj);
        ReflectionTestUtils.setField(cumplimiento, "retos", retos);
        when(retos.activos()).thenReturn(true);
        ReflectionTestUtils.setField(cumplimiento, "zonaUsuarioService", zonaUsuarioService);
        usuario = new Usuario();
        usuario.setUsuarioId(7);
        // Alta hace mucho: no es un recién llegado.
        usuario.setFechaRegistro(LocalDateTime.of(2026, 1, 1, 10, 0));
        when(usuarioDAO.findById(7)).thenReturn(usuario);
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(MADRID);
        // El reloj simulado calcula «hoy» con la zona del usuario, como el real.
        when(reloj.hoyDe(usuario)).thenAnswer(inv -> ahora.atZone(MADRID).toLocalDate());
        when(reloj.ahoraUtc()).thenReturn(LocalDateTime.of(2026, 10, 8, 22, 30));
        when(rachaService.dias(7)).thenReturn(Set.of());
        when(usuarioRetoDAO.contarVencidos(eq(7), any())).thenReturn(0L);
    }

    private void actividad(LocalDate... dias) {
        when(rachaService.dias(7)).thenReturn(Set.of(dias));
    }

    @Test
    void hoy_esElDelUsuario_enSuZona() {
        // En UTC aún es jueves: la actividad del viernes es de hoy.
        actividad(VIERNES);
        assertEquals(AvanceDeHoy.COMPLETO, cumplimiento.comoVaHoy(7));
        assertTrue(cumplimiento.hoyCumplido(7));
    }

    @Test
    void completo_conActividadHoyYBandejaVacia() {
        actividad(VIERNES);
        assertEquals(AvanceDeHoy.COMPLETO, cumplimiento.comoVaHoy(7));
    }

    @Test
    void empezado_conActividadHoyYRetosEnLaBandeja() {
        actividad(VIERNES);
        when(usuarioRetoDAO.contarVencidos(eq(7), any())).thenReturn(2L);
        assertEquals(AvanceDeHoy.EMPEZADO, cumplimiento.comoVaHoy(7));
        assertFalse(cumplimiento.hoyCumplido(7));
    }

    @Test
    void sinActividadHoy_conBandejaVacia_noEsCompleto() {
        actividad(VIERNES.minusDays(1));
        assertEquals(SIN_EMPEZAR, cumplimiento.comoVaHoy(7));
        assertFalse(cumplimiento.hoyCumplido(7));
    }

    @Test
    void ausente_conTresDiasSinActividad_noConDos() {
        // Última el lunes: martes, miércoles y jueves sin nada.
        actividad(VIERNES.minusDays(4));
        assertEquals(AUSENTE, cumplimiento.comoVaHoy(7));
        // Última el martes: dos días sin nada.
        actividad(VIERNES.minusDays(3));
        assertEquals(SIN_EMPEZAR, cumplimiento.comoVaHoy(7));
    }

    @Test
    void sinActividad_cuentaDesdeElAlta() {
        assertEquals(AUSENTE, cumplimiento.comoVaHoy(7), "alta hace meses, ninguna actividad");
        usuario.setFechaRegistro(LocalDateTime.of(2026, 10, 7, 10, 0));
        assertEquals(SIN_EMPEZAR, cumplimiento.comoVaHoy(7), "recién llegado: dormida, no triste");
    }

    @Test
    void recienLlegadoSinNada_esSinEmpezar() {
        usuario.setFechaRegistro(LocalDateTime.of(2026, 10, 8, 20, 0));
        assertEquals(SIN_EMPEZAR, cumplimiento.comoVaHoy(7));
    }

    private static final LocalDate SABADO = VIERNES.plusDays(1);

    @Test
    void proximosDias_conActividadHoy_cuentanDesdeHoy() {
        actividad(VIERNES);
        assertEquals(List.of(SIN_EMPEZAR, SIN_EMPEZAR, SIN_EMPEZAR, AUSENTE, AUSENTE, AUSENTE, AUSENTE),
                cumplimiento.comoVaLosProximosDias(7, 7));
    }

    @Test
    void proximosDias_sinActividadYRecienDadoDeAlta_cuentanDesdeElAlta() {
        usuario.setFechaRegistro(LocalDateTime.of(2026, 10, 7, 10, 0));
        assertEquals(List.of(SIN_EMPEZAR, AUSENTE, AUSENTE), cumplimiento.comoVaLosProximosDias(7, 3));
    }

    @Test
    void proximosDias_elDiaQuePasaAAusente_esElTerceroSinActividad() {
        actividad(VIERNES.minusDays(1));
        assertEquals(List.of(SIN_EMPEZAR, SIN_EMPEZAR, AUSENTE, AUSENTE), cumplimiento.comoVaLosProximosDias(7, 4));
    }

    @Test
    void proximosDias_cadaDiaEsLoQueDariaComoVaHoyEseDia() {
        actividad(VIERNES.minusDays(2));
        List<AvanceDeHoy> previstos = cumplimiento.comoVaLosProximosDias(7, 7);
        assertEquals(7, previstos.size());
        for (int i = 1; i <= 7; i++) {
            ahora = AHORA.plus(i, java.time.temporal.ChronoUnit.DAYS);
            assertEquals(cumplimiento.comoVaHoy(7), previstos.get(i - 1), "día +" + i);
        }
        assertTrue(previstos.contains(SIN_EMPEZAR) && previstos.contains(AUSENTE));
    }

    @Test
    void proximosDias_sinDiasOSinUsuario() {
        assertEquals(List.of(), cumplimiento.comoVaLosProximosDias(7, 0));
        when(usuarioDAO.findById(7)).thenReturn(null);
        assertEquals(List.of(SIN_EMPEZAR, SIN_EMPEZAR), cumplimiento.comoVaLosProximosDias(7, 2));
    }

    @Test
    void enUso_conActividadEnTresDiasDistintosDeLosUltimos14_noConDos() {
        actividad(VIERNES, VIERNES.minusDays(6), VIERNES.minusDays(13));
        assertTrue(cumplimiento.enUso(7));
        actividad(VIERNES, VIERNES.minusDays(6));
        assertFalse(cumplimiento.enUso(7), "probar un par de días no es usarlo");
    }

    @Test
    void enUso_elDiaQuinceAtras_noCuenta() {
        actividad(VIERNES, VIERNES.minusDays(6), VIERNES.minusDays(14));
        assertFalse(cumplimiento.enUso(7));
    }

    @Test
    void usoReciente_conAlgunaActividadEnLosUltimos14Dias() {
        actividad(VIERNES.minusDays(13));
        assertTrue(cumplimiento.usoReciente(7));
        actividad(VIERNES.minusDays(14));
        assertFalse(cumplimiento.usoReciente(7), "el día 15 atrás no cuenta");
        actividad();
        assertFalse(cumplimiento.usoReciente(7));
    }

    @Test
    void sinUsuario_noEnUso_niCumplido() {
        when(usuarioDAO.findById(7)).thenReturn(null);
        assertFalse(cumplimiento.enUso(7));
        assertFalse(cumplimiento.usoReciente(7));
        assertFalse(cumplimiento.hoyCumplido(7));
        assertEquals(SIN_EMPEZAR, cumplimiento.comoVaHoy(7));
    }
}
