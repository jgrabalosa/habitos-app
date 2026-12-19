package com.norday.core.model;

/**
 * Las respuestas de «¿Cómo nos conociste?» (D-132), con el código que mandan
 * las apps. SALTADO es «Saltar». La migración V51 lleva la misma lista en su
 * CHECK: una opción nueva va en los dos sitios (y en las apps).
 */
public enum OpcionComoConocio {
    INSTAGRAM,
    TIKTOK,
    YOUTUBE,
    THREADS,
    PINTEREST,
    LINKEDIN,
    GOOGLE_PLAY,
    RECOMENDACION,
    OTRO,
    SALTADO;

    /** La opción de ese código exacto, o null si no está en la lista. */
    public static OpcionComoConocio deCodigo(String codigo) {
        if (codigo == null) {
            return null;
        }
        for (OpcionComoConocio o : values()) {
            if (o.name().equals(codigo)) {
                return o;
            }
        }
        return null;
    }
}
