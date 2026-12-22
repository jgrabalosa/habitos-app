package com.norday.conocimiento.model;

import com.norday.conocimiento.model.CalculoRacha.Racha;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalculoRachaTest {

    private static LocalDate dia(int n) {
        return LocalDate.of(2026, 3, 1).plusDays(n - 1L);
    }

    private static Set<LocalDate> dias(int... numeros) {
        Set<LocalDate> dias = new HashSet<>();
        for (int n : numeros) {
            dias.add(dia(n));
        }
        return dias;
    }

    private static Set<LocalDate> del(int desde, int hasta) {
        return dias(IntStream.rangeClosed(desde, hasta).toArray());
    }

    private static void esperar(Racha racha, int dias, boolean hoyCuenta, int protectores,
                                boolean protegidaAyer, int mejor) {
        assertEquals(new Racha(dias, hoyCuenta, protectores, protegidaAyer, mejor), racha);
    }

    @Test
    void sinActividad() {
        esperar(CalculoRacha.calcular(dias(), dia(5)), 0, false, 0, false, 0);
    }

    @Test
    void hoyCuenta() {
        esperar(CalculoRacha.calcular(dias(1, 2), dia(2)), 2, true, 0, false, 2);
    }

    @Test
    void hoySinActividadNoEsUnHueco() {
        esperar(CalculoRacha.calcular(dias(1, 2), dia(3)), 2, false, 0, false, 2);
    }

    @Test
    void sinProtectorSePierde() {
        esperar(CalculoRacha.calcular(dias(1, 2), dia(4)), 0, false, 0, false, 2);
    }

    @Test
    void alTercerDiaGanaProtector() {
        esperar(CalculoRacha.calcular(dias(1, 2, 3), dia(3)), 3, true, 1, false, 3);
    }

    @Test
    void elProtectorSalvaAyer() {
        esperar(CalculoRacha.calcular(dias(1, 2, 3), dia(5)), 3, false, 0, true, 3);
    }

    @Test
    void elDiaProtegidoNoSuma() {
        esperar(CalculoRacha.calcular(dias(1, 2, 3, 5), dia(5)), 4, true, 0, true, 4);
    }

    @Test
    void protegidoYSinActividadHoy() {
        esperar(CalculoRacha.calcular(dias(1, 2, 3, 5), dia(6)), 4, false, 0, false, 4);
    }

    @Test
    void elSegundoHuecoNoTieneProtector() {
        esperar(CalculoRacha.calcular(dias(1, 2, 3), dia(6)), 0, false, 0, false, 3);
    }

    @Test
    void sieteDiasDanElSegundoProtector() {
        esperar(CalculoRacha.calcular(del(1, 7), dia(7)), 7, true, 2, false, 7);
    }

    @Test
    void elTercerProtectorNoCabe() {
        esperar(CalculoRacha.calcular(del(1, 14), dia(14)), 14, true, 2, false, 14);
    }

    @Test
    void losDosProtectoresSeGastanYLuegoSePierde() {
        esperar(CalculoRacha.calcular(del(1, 14), dia(17)), 14, false, 0, true, 14);
        esperar(CalculoRacha.calcular(del(1, 14), dia(18)), 0, false, 0, false, 14);
    }

    @Test
    void unaLecturaTardiaRellenaElHueco() {
        esperar(CalculoRacha.calcular(dias(1, 2, 4, 5), dia(5)), 2, true, 0, false, 2);
        esperar(CalculoRacha.calcular(dias(1, 2, 3, 4, 5), dia(5)), 5, true, 1, false, 5);
    }

    @Test
    void losDiasFuturosNoCuentan() {
        esperar(CalculoRacha.calcular(dias(1, 2, 9), dia(2)), 2, true, 0, false, 2);
    }

    @Test
    void haVuelto_conTresDiasEnterosFuera_noConDos() {
        assertFalse(CalculoRacha.haVuelto(dias(1, 4), dia(4), 3));
        assertTrue(CalculoRacha.haVuelto(dias(1, 5), dia(5), 3));
    }

    @Test
    void haVuelto_noCuentaLosDiasPosterioresAHoy_niUnSoloDia() {
        assertFalse(CalculoRacha.haVuelto(dias(1, 9), dia(4), 3));
        assertFalse(CalculoRacha.haVuelto(dias(1), dia(9), 3));
        assertFalse(CalculoRacha.haVuelto(dias(), dia(9), 3));
    }
}
