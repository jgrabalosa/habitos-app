package com.norday.conocimiento.contenido;

/** El audio de una píldora: {@code tipo} es voz-quim o voz-ia. */
public record AudioLeido(String tipo, String url, int segundos) {}
