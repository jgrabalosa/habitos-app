package com.norday.conocimiento.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuándo se abre cada nivel de un subtema y cuándo se gana cada medalla. Todo
 * por proporción y hacia arriba: ningún tamaño fijo. Cuentas sin base de datos;
 * quien guarda lo ya abierto y lo ya ganado es UsuarioTemario.
 */
public final class ReglasSubtema {

    /** Cuatro medallas: un cuarto, la mitad, tres cuartos y entero. */
    public static final int CUARTOS = 4;

    private ReglasSubtema() {}

    /**
     * Cuántas del subtema hay que leer para abrir ese nivel: el 2, un tercio de
     * las de nivel 1; el 3, la mitad de las de nivel 1 y 2 juntas. Un nivel sin
     * píldoras no pide nada, así que no bloquea.
     */
    public static int pildorasParaNivel(int nivel, int deNivelUno, int deNivelDos) {
        return switch (nivel) {
            case 1 -> 0;
            case 2 -> haciaArriba(deNivelUno, 3);
            default -> haciaArriba(deNivelUno + deNivelDos, 2);
        };
    }

    /** El nivel más alto que toca con esas leídas del subtema. */
    public static int nivelAbierto(int deNivelUno, int deNivelDos, int leidas) {
        if (leidas < pildorasParaNivel(2, deNivelUno, deNivelDos)) return 1;
        if (leidas < pildorasParaNivel(3, deNivelUno, deNivelDos)) return 2;
        return 3;
    }

    /** Cuántas hay que leer para la medalla de ese cuarto (1 a 4). */
    public static int pildorasPara(int cuarto, int total) {
        return haciaArriba(total * cuarto, CUARTOS);
    }

    /** Hasta qué cuarto se llega con esas leídas: de 0 a 4. */
    public static int medallas(int total, int leidas) {
        int medallas = 0;
        for (int cuarto = 1; total > 0 && cuarto <= CUARTOS; cuarto++) {
            if (leidas >= pildorasPara(cuarto, total)) medallas = cuarto;
        }
        return medallas;
    }

    /**
     * Las medallas que tiene un subtema de ese tamaño. Con menos de cuatro
     * píldoras, varias piden lo mismo: se queda la más alta de cada una, para
     * que la última sea siempre la de tenerlo entero.
     */
    public static List<Integer> cuartos(int total) {
        List<Integer> cuartos = new ArrayList<>();
        for (int cuarto = 1; total > 0 && cuarto <= CUARTOS; cuarto++) {
            if (cuarto == CUARTOS || pildorasPara(cuarto, total) < pildorasPara(cuarto + 1, total)) {
                cuartos.add(cuarto);
            }
        }
        return cuartos;
    }

    private static int haciaArriba(int cuantas, int entre) {
        return (cuantas + entre - 1) / entre;
    }
}
