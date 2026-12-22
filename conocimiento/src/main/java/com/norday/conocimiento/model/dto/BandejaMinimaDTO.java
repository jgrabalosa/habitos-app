package com.norday.conocimiento.model.dto;

/** {@code primero}: null sin pendientes, pero siempre presente en el JSON. */
public record BandejaMinimaDTO(int pendientes, int limite, int faltan, PrimerRetoDTO primero) {}
