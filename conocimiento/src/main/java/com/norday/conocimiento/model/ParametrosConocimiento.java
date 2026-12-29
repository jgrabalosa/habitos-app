package com.norday.conocimiento.model;

import java.time.Duration;
import java.time.LocalTime;
import java.util.List;

/**
 * Los números de Norday Conocimiento, en un solo sitio.
 *
 * El premio se calibra contra Norday Habits (un día de hábito son 25 monedas y
 * 5 XP): tres lecturas y dos aciertos, unos cinco minutos, dan lo mismo.
 */
public final class ParametrosConocimiento {

    /**
     * El interruptor de los retos. Con {@code false} no se enseñan ni cuentan
     * (ni el pegado a la píldora, ni la bandeja, ni el freno, ni sus logros) y
     * leer una píldora no programa ninguno; el código, las tablas y los retos
     * del contenido siguen ahí. Se pregunta a InterruptorRetos, no aquí.
     */
    public static final boolean RETOS_ACTIVOS = false;

    /** Con estos retos atrasados (vencidos antes de hoy) no se abre una segunda píldora nueva en el día. */
    public static final int LIMITE_ATRASADOS = 5;

    /** El freno no actúa hasta haber usado la app en más días distintos que estos, contando hoy. */
    public static final int DIAS_SIN_FRENO = 3;

    /** Los que enseña la bandeja de una vez, y los que se dejan por día tras una ausencia. */
    public static final int RETOS_POR_SESION = 8;

    /** A cuántos días de la lectura vence cada reto no inmediato, en su orden. */
    public static final List<Integer> DIAS_RETOS = List.of(1, 7, 21);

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

    /** Cuántas píldoras da Match de una vez. */
    public static final int PILDORAS_POR_MATCH = 5;

    /** La racha gana un protector al llegar a estos días y a cada múltiplo de los siguientes. */
    public static final int DIAS_PRIMER_PROTECTOR = 3;
    public static final int DIAS_POR_PROTECTOR = 7;
    public static final int MAXIMO_PROTECTORES = 2;

    /** Ánimo de Nori: «en uso» = actividad en 3 días distintos de los últimos 14; «ausente» = 3 días enteros sin ella. */
    public static final int DIAS_EN_USO = 14;
    public static final int DIAS_CON_ACTIVIDAD_PARA_EN_USO = 3;
    public static final int DIAS_SIN_ACTIVIDAD_PARA_AUSENTE = 3;

    /**
     * Logros: un nivel cuenta como completo si tiene al menos estas píldoras, y
     * una ruta, si tiene al menos estas. Con una sola píldora por nivel, el
     * logro saltaría con la primera lectura.
     */
    public static final int MINIMO_NIVEL_PARA_LOGRO = 3;
    public static final int MINIMO_RUTA_PARA_LOGRO = 5;

    /** Logros: un reto está «recordado» si se acierta tras estos días sin verlo ni leer su píldora. */
    public static final int DIAS_PARA_RECORDAR = 7;

    /** Lo más antigua que puede llegar una lectura (la cola sin conexión). */
    public static final Duration ANTIGUEDAD_MAXIMA_LECTURA = Duration.ofDays(7);

    /** La hora del aviso diario de quien no ha elegido otra. */
    public static final LocalTime HORA_AVISO = LocalTime.of(20, 0);

    /**
     * Las monedas de cada medalla de un subtema (bronce, plata, oro y diamante):
     * las mismas que las series de Norday Habits y Norday Focus. Como todo logro,
     * no gastan el tope diario. Al cambiarlo, el catálogo se pone al día en el
     * siguiente arranque; a quien ya la tenga no se le paga la diferencia.
     */
    public static final List<Integer> PUNTOS_MEDALLAS = List.of(50, 100, 250, 250);

    /** El aviso diario se calla si lleva más de estos días sin leer: no se persigue a quien se ha ido. */
    public static final int DIAS_CON_AVISO = 14;

    /** Cuánto después de su hora sigue valiendo el aviso (barridos perdidos). */
    public static final int MINUTOS_MARGEN_AVISO = 60;

    private ParametrosConocimiento() {}
}
