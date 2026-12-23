package com.norday.conocimiento.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Los umbrales de un subtema, por proporción y siempre hacia arriba. */
class ReglasSubtemaTest {

    /** Seis, cuatro y dos: el subtema de doce. Quince, quince y quince: el ejemplo grande. */
    @ParameterizedTest
    @CsvSource({
            "6, 4, 0, 1", "6, 4, 1, 1", "6, 4, 2, 2", "6, 4, 4, 2", "6, 4, 5, 3", "6, 4, 12, 3",
            "15, 15, 4, 1", "15, 15, 5, 2", "15, 15, 14, 2", "15, 15, 15, 3",
            // Cuatro y dos, las de la prueba: 4/3 y 6/2 hacia arriba.
            "4, 2, 1, 1", "4, 2, 2, 2", "4, 2, 3, 3",
            // Una sola de nivel 1.
            "1, 1, 0, 1", "1, 1, 1, 3"
    })
    void elNivelSeAbreConUnTercioYConLaMitad(int uno, int dos, int leidas, int nivel) {
        assertEquals(nivel, ReglasSubtema.nivelAbierto(uno, dos, leidas));
    }

    @Test
    void unNivelVacioNoBloquea() {
        assertEquals(1, ReglasSubtema.nivelAbierto(4, 0, 1));
        assertEquals(3, ReglasSubtema.nivelAbierto(4, 0, 2), "sin nivel 2, la mitad de las del 1");
        assertEquals(2, ReglasSubtema.nivelAbierto(0, 3, 0), "sin nivel 1, el 2 está abierto");
        assertEquals(3, ReglasSubtema.nivelAbierto(0, 3, 2));
        assertEquals(3, ReglasSubtema.nivelAbierto(0, 0, 0));
    }

    @Test
    void conDoceSonTresSeisNueveYDoce() {
        assertEquals(List.of(1, 2, 3, 4), ReglasSubtema.cuartos(12));
        assertEquals(List.of(3, 6, 9, 12),
                ReglasSubtema.cuartos(12).stream().map(c -> ReglasSubtema.pildorasPara(c, 12)).toList());
        assertEquals(0, ReglasSubtema.medallas(12, 2));
        assertEquals(1, ReglasSubtema.medallas(12, 3));
        assertEquals(3, ReglasSubtema.medallas(12, 11));
        assertEquals(4, ReglasSubtema.medallas(12, 12));
    }

    @Test
    void siNoSaleExactoVaHaciaArriba() {
        assertEquals(List.of(2, 3, 5, 6),
                ReglasSubtema.cuartos(6).stream().map(c -> ReglasSubtema.pildorasPara(c, 6)).toList());
        assertEquals(0, ReglasSubtema.medallas(6, 1));
    }

    @Test
    void conMenosDeCuatroNoSeRepiteUmbralYLaUltimaEsLaDeTenerloEntero() {
        assertEquals(List.of(1, 2, 4), ReglasSubtema.cuartos(3));
        assertEquals(List.of(2, 4), ReglasSubtema.cuartos(2));
        assertEquals(List.of(4), ReglasSubtema.cuartos(1));
        assertEquals(List.of(), ReglasSubtema.cuartos(0));
        assertEquals(2, ReglasSubtema.medallas(2, 1));
        assertEquals(4, ReglasSubtema.medallas(1, 1));
        assertEquals(0, ReglasSubtema.medallas(0, 0));
    }
}
