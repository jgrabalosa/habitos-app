package com.norday.gamificacion.model.dto;

import java.time.Instant;

/**
 * Una comida del recetario de Nori. Sin probar: probada false, primeraVez null
 * y veces 0.
 */
public record RecetarioComidaDTO(String codigo, String nombre, boolean probada,
                                 Instant primeraVez, int veces, boolean aLaVenta) {
}
