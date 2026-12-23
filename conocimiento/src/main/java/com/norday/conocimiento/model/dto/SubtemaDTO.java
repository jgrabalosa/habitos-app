package com.norday.conocimiento.model.dto;

/**
 * Un subtema (en la base, temario) en «Tus temas». {@code total}: todas sus
 * píldoras activas, también las que aún no le salen.
 */
public record SubtemaDTO(int id, String codigo, String titulo, String descripcion, boolean elegido, int leidas,
                         int total) {}
