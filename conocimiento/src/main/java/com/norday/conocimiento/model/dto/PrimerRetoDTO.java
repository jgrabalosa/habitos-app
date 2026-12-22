package com.norday.conocimiento.model.dto;

/**
 * El reto que espera primero en la bandeja, para enseñarlo en Hoy: solo la
 * píldora a la que pertenece. Sin enunciado ni opciones.
 * {@code leidaEl}: yyyy-MM-dd o null.
 */
public record PrimerRetoDTO(int pildoraId, String titulo, String leidaEl, RamaDTO rama, String portadaSvg) {}
