package com.norday.conocimiento.model;

/**
 * Qué es cada tarjeta de una píldora (columna pildora_tarjeta.tipo, V39): Nori
 * abre, una pregunta sin respuesta correcta, las de contenido, la final con la
 * idea en una frase y Nori cierra. Solo la final va siempre.
 */
public enum TipoTarjeta {
    NORI_APERTURA,
    PREGUNTA,
    CONTENIDO,
    FINAL,
    NORI_CIERRE
}
