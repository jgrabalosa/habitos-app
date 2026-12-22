package com.norday.conocimiento.model.dto;

/**
 * Una píldora en cualquier lista: lo que se ve antes de abrirla. Sin el
 * contenido, a propósito: si viajara aquí, se saltaría el freno.
 * {@code estado}: un EstadoResumen. {@code ruta}: null si es suelta.
 */
public record PildoraResumenDTO(int id, String titulo, String gancho, int nivel, Integer minutos, String imagenUrl,
                                RamaDTO rama, RutaMinimaDTO ruta, String estado, boolean guardada) {}
