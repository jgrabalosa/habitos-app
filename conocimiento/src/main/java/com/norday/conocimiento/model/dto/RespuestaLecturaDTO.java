package com.norday.conocimiento.model.dto;

/** {@code retosProgramados}: los que han ido a la bandeja, sin contar el inmediato. */
public record RespuestaLecturaDTO(PremioDTO premio, RetoDTO retoInmediato, int retosProgramados, String estado) {}
