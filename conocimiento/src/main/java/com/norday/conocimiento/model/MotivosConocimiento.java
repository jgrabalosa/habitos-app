package com.norday.conocimiento.model;

/** El campo {@code motivo} de los errores: lo que mira la app para saber qué hacer. */
public final class MotivosConocimiento {

    /** 409: hay retos esperando y la píldora es nueva. Lleva pendientes y limite. */
    public static final String BANDEJA_LLENA = "BANDEJA_LLENA";
    /** 409: la píldora está en un nivel sin abrir. */
    public static final String NIVEL_CERRADO = "NIVEL_CERRADO";
    /** 409: el reto no ha vencido, o no es de este usuario. */
    public static final String RETO_NO_PENDIENTE = "RETO_NO_PENDIENTE";
    /** 409: esa clave ya guardó otra cosa. */
    public static final String CLAVE_REUTILIZADA = "CLAVE_REUTILIZADA";
    /** 400: la opción no es una de las del reto. */
    public static final String OPCION_INVALIDA = "OPCION_INVALIDA";
    /** 400: falta un campo o no tiene su formato. */
    public static final String PETICION_INVALIDA = "PETICION_INVALIDA";
    /** 400: la lectura es de hace más de siete días. */
    public static final String LECTURA_ANTIGUA = "LECTURA_ANTIGUA";
    /** 400: ha apagado todos los temas; al menos uno encendido. */
    public static final String FALTA_UN_TEMA = "FALTA_UN_TEMA";
    /** 404. */
    public static final String NO_ENCONTRADO = "NO_ENCONTRADO";
    /** 503: se reintenta más tarde con la misma clave. */
    public static final String TEMPORAL = "TEMPORAL";

    private MotivosConocimiento() {}
}
