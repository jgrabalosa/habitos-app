package com.norday.enfoque.model;

/**
 * Cómo cuenta el tiempo una sesión (V50, D-122).
 *
 * CUENTA_ATRAS: lo de siempre, hasta la duración elegida. CRONOMETRO: cuenta
 * hacia arriba hasta que el usuario la para; su duración objetivo es el tope
 * ({@code SesionEnfoqueService.TOPE_CRONOMETRO_MIN}) y pararla con más de
 * diez minutos es completarla.
 */
public enum ModoSesion {
    CUENTA_ATRAS,
    CRONOMETRO
}
