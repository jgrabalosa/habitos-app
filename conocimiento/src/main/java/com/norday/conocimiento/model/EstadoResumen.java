package com.norday.conocimiento.model;

/**
 * Cómo está una píldora para el usuario, para pintarla en cualquier lista. No
 * se guarda: sale de sus lecturas, sus respuestas, la cola y el candado.
 */
public enum EstadoResumen {
    NUEVA,
    EN_COLA,
    /** Leída, con el reto inmediato sin contestar. */
    FALTA_RETO,
    HECHA,
    /** En un nivel sin abrir. */
    BLOQUEADA
}
