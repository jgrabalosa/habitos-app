package com.norday.conocimiento.model.dto;

import java.util.List;

/**
 * Unas cuantas píldoras que aún no tiene, en el orden en que se enseñan.
 *
 * @param fin     un FinMatch si no hay ninguna; null si las hay, o si las que
 *                hay son justo las que se pidió excluir.
 * @param porLeer cuántas tiene «por leer», de todos los subtemas.
 * @param hayMas  si le quedan por conseguir en subtemas que no está mirando.
 */
public record MatchDTO(List<TarjetaMatchDTO> pildoras, String fin, int porLeer, boolean hayMas) {}
