package com.norday.gamificacion;

import com.norday.gamificacion.model.AvanceDeHoy;
import com.norday.gamificacion.service.CumplimientoCombinado;
import com.norday.gamificacion.service.CumplimientoDiarioPort;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;

import static com.norday.gamificacion.model.AvanceDeHoy.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * El ánimo de la mascota con varias apps: solo cuentan las que el usuario usa,
 * y con una sola, su respuesta tal cual.
 */
class CumplimientoCombinadoTest {

    /** Una app de mentira: si está en uso, cómo va y si está cumplida. */
    private record App(boolean enUso, AvanceDeHoy avance) implements CumplimientoDiarioPort {
        @Override public boolean hoyCumplido(int usuarioId) { return avance == COMPLETO; }
        @Override public boolean enUso(int usuarioId) { return enUso; }
        @Override public AvanceDeHoy comoVaHoy(int usuarioId) { return avance; }
        @Override public List<AvanceDeHoy> comoVaLosProximosDias(int usuarioId, int dias) {
            return Collections.nCopies(dias, avance);
        }
    }

    private static CumplimientoCombinado con(CumplimientoDiarioPort... apps) {
        CumplimientoCombinado combinado = new CumplimientoCombinado();
        ReflectionTestUtils.setField(combinado, "cumplimientos", List.<CumplimientoDiarioPort>of(apps));
        return combinado;
    }

    /** Una app que se ha tocado hace poco pero aún no está en uso (Focus con menos de tres días). */
    private record Probada(AvanceDeHoy avance) implements CumplimientoDiarioPort {
        @Override public boolean hoyCumplido(int usuarioId) { return avance == COMPLETO; }
        @Override public boolean enUso(int usuarioId) { return false; }
        @Override public boolean usoReciente(int usuarioId) { return true; }
        @Override public AvanceDeHoy comoVaHoy(int usuarioId) { return avance; }
        @Override public List<AvanceDeHoy> comoVaLosProximosDias(int usuarioId, int dias) {
            return Collections.nCopies(dias, avance);
        }
    }

    @Test
    void laAppProbada_noCuentaSiHayOtraEnUso() {
        // Habits en uso y completo; Focus probado a medias: Focus no lo baja (12-dic-2026).
        assertEquals(COMPLETO, con(new App(true, COMPLETO), new Probada(EMPEZADO)).comoVaHoy(1));
        assertTrue(con(new App(true, COMPLETO), new Probada(EMPEZADO)).hoyCumplido(1));
        for (AvanceDeHoy probada : AvanceDeHoy.values()) {
            assertEquals(COMPLETO, con(new App(true, COMPLETO), new Probada(probada)).comoVaHoy(1));
            assertEquals(EMPEZADO, con(new App(true, EMPEZADO), new Probada(probada)).comoVaHoy(1));
        }
    }

    // ── Lo hecho hoy en cualquier app la alegra (Quim, 28-dic-2026) ──

    @Test
    void laAppProbada_conAlgoHoy_laAlegra_aunqueLaDeSiempreEsteSinTocar() {
        for (AvanceDeHoy hecho : List.of(EMPEZADO, COMPLETO)) {
            assertEquals(EMPEZADO, con(new App(true, AUSENTE), new Probada(hecho)).comoVaHoy(1));
            assertEquals(EMPEZADO, con(new App(true, SIN_EMPEZAR), new Probada(hecho)).comoVaHoy(1));
            // Alegrar no es cumplir: lo de hoy de la app en uso sigue sin hacer.
            assertFalse(con(new App(true, AUSENTE), new Probada(hecho)).hoyCumplido(1));
        }
    }

    @Test
    void triste_soloSiTampocoHayNadaEnLaAppProbada() {
        assertEquals(SIN_EMPEZAR, con(new App(true, AUSENTE), new Probada(SIN_EMPEZAR)).comoVaHoy(1));
        assertEquals(AUSENTE, con(new App(true, AUSENTE), new Probada(AUSENTE)).comoVaHoy(1));
        assertEquals(SIN_EMPEZAR, con(new App(true, SIN_EMPEZAR), new Probada(AUSENTE)).comoVaHoy(1));
        // Una app que no se ha tocado no quita ni pone.
        assertEquals(AUSENTE, con(new App(true, AUSENTE), new App(false, SIN_EMPEZAR)).comoVaHoy(1));
    }

    @Test
    void proximosDias_conLaMismaReglaQueHoy() {
        assertEquals(List.of(EMPEZADO, EMPEZADO),
                con(new App(true, AUSENTE), new Probada(COMPLETO)).comoVaLosProximosDias(1, 2));
        assertEquals(List.of(SIN_EMPEZAR, SIN_EMPEZAR),
                con(new App(true, AUSENTE), new Probada(SIN_EMPEZAR)).comoVaLosProximosDias(1, 2));
    }

    @Test
    void sinNingunaEnUso_cuentaLaProbada_yNoLasQueNoSeUsan() {
        // Solo Focus, recién empezado: la app sin usar no le quita el exultante.
        assertEquals(COMPLETO, con(new App(false, AUSENTE), new Probada(COMPLETO)).comoVaHoy(1));
        assertTrue(con(new App(false, SIN_EMPEZAR), new Probada(COMPLETO)).hoyCumplido(1));
        assertEquals(List.of(EMPEZADO),
                con(new App(false, AUSENTE), new Probada(EMPEZADO)).comoVaLosProximosDias(1, 1));
    }

    @Test
    void conUnaSolaApp_esSuRespuesta_tantoEnUsoComoSinUsar() {
        for (AvanceDeHoy avance : AvanceDeHoy.values()) {
            assertEquals(avance, con(new App(true, avance)).comoVaHoy(1));
            assertEquals(avance, con(new App(false, avance)).comoVaHoy(1));
            assertEquals(avance == COMPLETO, con(new App(true, avance)).hoyCumplido(1));
        }
    }

    @Test
    void laAppQueNoSeUsa_noCuenta() {
        // Solo Focus en uso: la app sin usar (ausente) no la pone triste.
        assertEquals(EMPEZADO, con(new App(false, AUSENTE), new App(true, EMPEZADO)).comoVaHoy(1));
        assertEquals(COMPLETO, con(new App(false, SIN_EMPEZAR), new App(true, COMPLETO)).comoVaHoy(1));
        assertTrue(con(new App(false, SIN_EMPEZAR), new App(true, COMPLETO)).hoyCumplido(1));
    }

    @Test
    void sinNingunaEnUso_cuentanTodas() {
        assertEquals(AUSENTE, con(new App(false, AUSENTE), new App(false, AUSENTE)).comoVaHoy(1));
        assertEquals(SIN_EMPEZAR, con(new App(false, SIN_EMPEZAR), new App(false, AUSENTE)).comoVaHoy(1));
        assertFalse(con(new App(false, SIN_EMPEZAR), new App(false, SIN_EMPEZAR)).hoyCumplido(1));
    }

    @Test
    void exultante_soloConTodasCompletas() {
        assertEquals(COMPLETO, con(new App(true, COMPLETO), new App(true, COMPLETO)).comoVaHoy(1));
        assertEquals(EMPEZADO, con(new App(true, COMPLETO), new App(true, SIN_EMPEZAR)).comoVaHoy(1));
        assertTrue(con(new App(true, COMPLETO), new App(true, COMPLETO)).hoyCumplido(1));
        assertFalse(con(new App(true, COMPLETO), new App(true, EMPEZADO)).hoyCumplido(1));
    }

    @Test
    void feliz_conAlgoEmpezado_triste_soloSiTodasAusentes() {
        assertEquals(EMPEZADO, con(new App(true, AUSENTE), new App(true, EMPEZADO)).comoVaHoy(1));
        assertEquals(AUSENTE, con(new App(true, AUSENTE), new App(true, AUSENTE)).comoVaHoy(1));
        assertEquals(SIN_EMPEZAR, con(new App(true, AUSENTE), new App(true, SIN_EMPEZAR)).comoVaHoy(1));
    }

    /** Una app de mentira con un avance distinto cada día. */
    private record AppPorDias(boolean enUso, List<AvanceDeHoy> dias) implements CumplimientoDiarioPort {
        @Override public boolean hoyCumplido(int usuarioId) { return false; }
        @Override public boolean enUso(int usuarioId) { return enUso; }
        @Override public AvanceDeHoy comoVaHoy(int usuarioId) { return SIN_EMPEZAR; }
        @Override public List<AvanceDeHoy> comoVaLosProximosDias(int usuarioId, int n) { return dias.subList(0, n); }
    }

    private static CumplimientoCombinado conDias(AppPorDias... apps) {
        CumplimientoCombinado combinado = new CumplimientoCombinado();
        ReflectionTestUtils.setField(combinado, "cumplimientos", List.<CumplimientoDiarioPort>of(apps));
        return combinado;
    }

    @Test
    void proximosDias_combinaDiaADia() {
        CumplimientoCombinado combinado = conDias(
                new AppPorDias(true, List.of(COMPLETO, COMPLETO, AUSENTE)),
                new AppPorDias(true, List.of(COMPLETO, SIN_EMPEZAR, AUSENTE)));
        assertEquals(List.of(COMPLETO, EMPEZADO, AUSENTE), combinado.comoVaLosProximosDias(1, 3));
    }

    @Test
    void proximosDias_soloCuentanLasAppsEnUso() {
        CumplimientoCombinado combinado = conDias(
                new AppPorDias(false, List.of(AUSENTE, AUSENTE)),
                new AppPorDias(true, List.of(COMPLETO, SIN_EMPEZAR)));
        assertEquals(List.of(COMPLETO, SIN_EMPEZAR), combinado.comoVaLosProximosDias(1, 2));
    }

    @Test
    void proximosDias_conUnaSolaApp_esLaSuya() {
        List<AvanceDeHoy> suyos = List.of(AUSENTE, SIN_EMPEZAR, EMPEZADO, COMPLETO);
        assertEquals(suyos, conDias(new AppPorDias(true, suyos)).comoVaLosProximosDias(1, 4));
        assertEquals(suyos, conDias(new AppPorDias(false, suyos)).comoVaLosProximosDias(1, 4));
    }

    @Test
    void proximosDias_sinNingunaEnUso_cuentanTodas() {
        CumplimientoCombinado combinado = conDias(
                new AppPorDias(false, List.of(AUSENTE)),
                new AppPorDias(false, List.of(AUSENTE)));
        assertEquals(List.of(AUSENTE), combinado.comoVaLosProximosDias(1, 1));
    }

    @Test
    void combinar_sinNada_esSinEmpezar() {
        assertEquals(SIN_EMPEZAR, CumplimientoCombinado.combinar(List.of()));
    }
}
