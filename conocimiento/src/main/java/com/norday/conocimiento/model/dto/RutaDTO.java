package com.norday.conocimiento.model.dto;

/** {@code portadaSvg}: la de su primera píldora con dibujo; null si ninguna lo tiene. */
public record RutaDTO(int id, String codigo, String titulo, String descripcion, int ramaId, int hechas, int total,
                      String portadaSvg) {}
