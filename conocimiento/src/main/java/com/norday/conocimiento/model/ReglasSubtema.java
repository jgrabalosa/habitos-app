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
     * El nivel más alto que toca con esas leídas del subtema: el 2, con un
     * tercio de las de nivel 1; el 3, con la mitad de las de nivel 1 y 2 juntas.
     * Un nivel sin píldoras no pide nada, así que no bloquea.
     */
    public static int nivelAbierto(int deNivelUno, int deNivelDos, int leidas) {
        if (leidas < haciaArriba(deNivelUno, 3)) return 1;
        if (leidas < haciaArriba(deNivelUno + deNivelDos, 2)) return 2;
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
