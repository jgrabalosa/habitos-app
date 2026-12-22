package com.norday.conocimiento.model.dto;

/** {@code vuelveEnDias}: null si es el inmediato, que no vuelve. */
public record ResultadoRespuestaDTO(boolean acierto, int correcta, String explicacion, PremioDTO premio,
                                    Integer vuelveEnDias, int pendientes, int faltan, boolean pildoraHecha) {}
