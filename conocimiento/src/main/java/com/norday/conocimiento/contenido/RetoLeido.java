package com.norday.conocimiento.contenido;

import java.util.List;

/** Un reto de una píldora, ya leído; {@code correcta} cuenta desde 0. */
public record RetoLeido(String codigo, boolean inmediato, String enunciado, List<String> opciones, int correcta,
                        String explicacion) {}
