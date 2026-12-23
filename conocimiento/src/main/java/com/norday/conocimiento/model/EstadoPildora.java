package com.norday.conocimiento.model;

/**
 * En qué punto está una píldora para un usuario. Que esté guardada va aparte
 * ({@link UsuarioPildora#isGuardada()}, V52), y que esté leída o hecha no sale
 * de aquí sino de lectura_pildora y respuesta_reto: al juntar un invitado con
 * una cuenta se queda la fila de la cuenta, que puede no saber de la lectura.
 *
 * DESCARTADA: dijo que no en Match. VISTA: deshizo ese «No», o la guardó sin
 * tenerla abierta; cuenta como si no la hubiera visto. EN_COLA: la tiene «por
 * leer». LEIDA: la terminó alguna vez.
 */
public enum EstadoPildora {
    DESCARTADA,
    VISTA,
    EN_COLA,
    LEIDA
}
