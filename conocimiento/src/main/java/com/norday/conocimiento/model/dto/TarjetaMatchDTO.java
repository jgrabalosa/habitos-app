package com.norday.conocimiento.model.dto;

/**
 * Una píldora en Match. {@code libro} y {@code autor}: los de su primera fuente,
 * o null. {@code portadaSvg}: null si no tiene dibujo.
 */
public record TarjetaMatchDTO(PildoraResumenDTO pildora, String libro, String autor, String portadaSvg,
                              CuentaSubtemaDTO subtema) {}
