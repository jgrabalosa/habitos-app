package com.norday.conocimiento.model.dto;

import java.util.List;

/**
 * {@code retosProgramados}: los que irán a la bandeja, sin contar el
 * inmediato. {@code diasRetos}: a cuántos días de la lectura vuelve cada uno.
 */
public record RespuestaLecturaDTO(PremioDTO premio, RetoDTO retoInmediato, int retosProgramados,
                                  List<Integer> diasRetos, String estado) {}
