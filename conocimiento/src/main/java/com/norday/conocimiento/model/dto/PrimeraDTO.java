package com.norday.conocimiento.model.dto;

/** Una de las portadas entre las que elegir la primera píldora. {@code portadaSvg} es null si no tiene dibujo. */
public record PrimeraDTO(PildoraResumenDTO pildora, String portadaSvg) {}
