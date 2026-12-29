package com.norday.conocimiento.model;

/** Por qué Match no tiene nada que enseñar. Cada uno lleva su texto y su salida en la app. */
public enum FinMatch {
    /** Quedan, pero en niveles sin abrir: salen al leer alguna de las que tiene por leer. */
    CERRADAS,
    /** Se pidió un solo subtema y ya no le queda ninguna por conseguir. */
    SUBTEMA,
    /** Las tiene todas y le falta leer. */
    POR_LEER,
    /** Las tiene todas leídas. */
    TODO_LEIDO,
    /** No hay ninguna píldora publicada. */
    SIN_PILDORAS
}
