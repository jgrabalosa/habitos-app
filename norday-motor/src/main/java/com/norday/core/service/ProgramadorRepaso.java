package com.norday.core.service;

import com.norday.core.model.EstadoRepaso;
import com.norday.core.model.NotaRepaso;
import com.norday.core.model.ResultadoRepaso;
import org.springframework.stereotype.Service;

/**
 * El repaso espaciado (FSRS-6): a partir del estado de algo que se repasa y
 * de si se recordaba, dice el estado nuevo y en cuántos días vuelve.
 *
 * Motor: no sabe qué se repasa ni guarda nada. Los días son naturales y los
 * cuenta quien llama (en la zona del usuario), no horas: con horas, algo
 * contestado por la noche y repasado a la mañana siguiente contaría como «el
 * mismo día» y no avanzaría nunca.
 *
 * Portado de py-fsrs 6.3.4 (https://github.com/open-spaced-repetition/py-fsrs),
 * con sus parámetros por defecto, solo con dos notas (Again y Good), sin
 * pasos de aprendizaje y sin azar (fuzz). Su licencia:
 *
 * MIT License
 *
 * Copyright (c) 2022 Open Spaced Repetition
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
@Service
public class ProgramadorRepaso {

    /** Con qué probabilidad de recordarlo se programa el repaso. */
    public static final double RETENCION = 0.9;
    public static final int DIAS_MINIMO = 1;
    public static final int DIAS_MAXIMO = 180;

    /** Los 21 parámetros por defecto de FSRS-6, en su orden (w0 a w20). */
    private static final double[] W = {
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
            1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542};

    private static final double DECAY = -W[20];
    private static final double FACTOR = Math.pow(0.9, 1 / DECAY) - 1;
    private static final double ESTABILIDAD_MINIMA = 0.001;
    /** Los valores de las notas en FSRS: Again, Good y Easy (esta, solo dentro de la dificultad). */
    private static final int AGAIN = 1;
    private static final int GOOD = 3;
    private static final int EASY = 4;

    /**
     * @param anterior          el estado guardado, o null si es la primera vez.
     * @param nota              si lo recordaba.
     * @param diasDesdeElUltimo días naturales desde el repaso anterior; 0 si
     *                          es el mismo día. La primera vez no se mira.
     */
    public ResultadoRepaso repasar(EstadoRepaso anterior, NotaRepaso nota, long diasDesdeElUltimo) {
        int g = nota == NotaRepaso.BIEN ? GOOD : AGAIN;
        double estabilidad;
        double dificultad;
        if (anterior == null) {
            estabilidad = Math.max(W[g - 1], ESTABILIDAD_MINIMA);
            dificultad = acotarDificultad(dificultadInicial(g));
        } else {
            double s = anterior.estabilidad();
            double d = anterior.dificultad();
            estabilidad = diasDesdeElUltimo < 1
                    ? estabilidadMismoDia(s, g)
                    : estabilidadSiguiente(s, d, recuerdo(s, diasDesdeElUltimo), g);
            dificultad = dificultadSiguiente(d, g);
        }
        return new ResultadoRepaso(new EstadoRepaso(estabilidad, dificultad), dias(estabilidad));
    }

    /** La probabilidad de recordarlo pasados esos días. */
    private static double recuerdo(double s, long dias) {
        return Math.pow(1 + FACTOR * dias / s, DECAY);
    }

    private static int dias(double s) {
        double intervalo = (s / FACTOR) * (Math.pow(RETENCION, 1 / DECAY) - 1);
        // Math.rint redondea al par, como el round de Python; Math.round no.
        double redondeado = Math.rint(intervalo);
        return (int) Math.min(Math.max(redondeado, DIAS_MINIMO), DIAS_MAXIMO);
    }

    private static double estabilidadMismoDia(double s, int g) {
        double sube = Math.exp(W[17] * (g - 3 + W[18])) * Math.pow(s, -W[19]);
        if (g == GOOD) {
            sube = Math.max(sube, 1.0);
        }
        return Math.max(s * sube, ESTABILIDAD_MINIMA);
    }

    private static double estabilidadSiguiente(double s, double d, double r, int g) {
        double nueva;
        if (g == AGAIN) {
            double largo = W[11] * Math.pow(d, -W[12]) * (Math.pow(s + 1, W[13]) - 1)
                    * Math.exp((1 - r) * W[14]);
            double corto = s / Math.exp(W[17] * W[18]);
            nueva = Math.min(largo, corto);
        } else {
            nueva = s * (1 + Math.exp(W[8]) * (11 - d) * Math.pow(s, -W[9])
                    * (Math.exp((1 - r) * W[10]) - 1));
        }
        return Math.max(nueva, ESTABILIDAD_MINIMA);
    }

    private static double dificultadInicial(int g) {
        return W[4] - Math.exp(W[5] * (g - 1)) + 1;
    }

    private static double dificultadSiguiente(double d, int g) {
        double cambio = -(W[6] * (g - 3));
        double amortiguada = d + (10.0 - d) * cambio / 9.0;
        // La referencia es la dificultad inicial de Easy, sin acotar.
        return acotarDificultad(W[7] * dificultadInicial(EASY) + (1 - W[7]) * amortiguada);
    }

    private static double acotarDificultad(double d) {
        return Math.min(Math.max(d, 1.0), 10.0);
    }
}
