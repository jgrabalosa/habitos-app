package com.norday.conocimiento.model;

import java.time.Duration;
import java.time.LocalTime;

/**
 * Los números de Norday Conocimiento, en un solo sitio.
 *
 * El premio se calibra contra Norday Habits (un día de hábito son 25 monedas y
 * 5 XP): tres lecturas y dos aciertos, unos cinco minutos, dan lo mismo.
 */
public final class ParametrosConocimiento {

    /** Con estos retos esperando no se abre una píldora nueva; y los que enseña la bandeja. */
    public static final int LIMITE_RETOS_PENDIENTES = 5;

    /** Por terminar una píldora, solo la primera vez. */
    public static final int MONEDAS_LECTURA = 5;
    public static final int XP_LECTURA = 1;

    /** Por contestar un reto, se acierte o no. */
    public static final int MONEDAS_RESPUESTA = 2;
    /** Lo que añade acertar. */
    public static final int MONEDAS_ACIERTO = 3;
    public static final int XP_ACIERTO = 1;

    /** Lo más que pagan las lecturas y las respuestas de un día del usuario, sumadas. */
    public static final int TOPE_MONEDAS_DIA = 60;
    public static final int TOPE_XP_DIA = 12;

    /** El nivel siguiente se abre con la mitad de este hecha, y nunca con menos de estas. */
    public static final int MINIMO_PARA_ABRIR_NIVEL = 3;

    /** Lo más antigua que puede llegar una lectura (la cola sin conexión). */
    public static final Duration ANTIGUEDAD_MAXIMA_LECTURA = Duration.ofDays(7);

    /** La hora del aviso diario de quien no ha elegido otra. */
    public static final LocalTime HORA_AVISO = LocalTime.of(20, 0);

    private ParametrosConocimiento() {}
}
