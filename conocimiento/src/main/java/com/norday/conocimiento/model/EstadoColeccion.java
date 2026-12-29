package com.norday.conocimiento.model;

/**
 * Cómo está una píldora en la Biblioteca: LEIDA (terminó de leerla), POR_LEER
 * (le dijo que sí y no la ha terminado) o TAPADA (aún no la tiene: sale en gris
 * y sin decir cuál es).
 */
public enum EstadoColeccion {
    LEIDA,
    POR_LEER,
    TAPADA
}
