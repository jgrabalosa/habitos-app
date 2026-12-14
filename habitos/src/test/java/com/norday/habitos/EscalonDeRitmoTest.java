package com.norday.habitos;

import com.norday.habitos.model.CalculoRitmo;
import com.norday.habitos.model.CalculoRitmo.RitmoLeido;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * T-121c: el escalón de la serie RITMO (0 ninguno, 1 «Buen ritmo», 2 «Gran
 * ritmo», 3 «Imparable») sale de la misma cuenta que los logros de ritmo. Los
 * umbrales son los de la decisión D5: 0,60, 0,80 y 0,95.
 */
class EscalonDeRitmoTest {

    private static RitmoLeido quieto(double valor) {
        return new RitmoLeido(valor, valor);
    }

    @Test
    void sinHabitosOSinLlegarABuenRitmo_escalon0() {
        assertEquals(0, CalculoRitmo.escalonDeRitmo(List.of()));
        assertEquals(0, CalculoRitmo.escalonDeRitmo(List.of(quieto(0.50), quieto(0.59))));
    }

    @Test
    void cuentaElMejorHabito_noLaMedia() {
        assertEquals(1, CalculoRitmo.escalonDeRitmo(List.of(quieto(0.60), quieto(0.10))));
        assertEquals(2, CalculoRitmo.escalonDeRitmo(List.of(quieto(0.80), quieto(0.10))));
        assertEquals(3, CalculoRitmo.escalonDeRitmo(List.of(quieto(0.95), quieto(0.10))));
    }

    @Test
    void elEscalon_eselNumeroDeLogrosDeHabitoQueSeCumplen() {
        for (double valor : new double[]{0.30, 0.59, 0.60, 0.79, 0.80, 0.94, 0.95, 1.0}) {
            List<RitmoLeido> ritmos = List.of(quieto(valor));
            long cumplidosDeHabito = CalculoRitmo.logrosDeRitmo(ritmos, Optional.empty()).stream()
                    .filter(c -> c.equals("RITMO_BUENO") || c.equals("RITMO_FUERTE") || c.equals("RITMO_IMPARABLE"))
                    .count();
            assertEquals(cumplidosDeHabito, CalculoRitmo.escalonDeRitmo(ritmos), "ritmo " + valor);
        }
    }
}
