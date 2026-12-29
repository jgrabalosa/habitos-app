package com.norday.conocimiento.model.dto;

import java.util.List;

/**
 * {@code limite}: cuántos enseña como mucho. {@code pendientes} y
 * {@code atrasados}: vencidos, y vencidos antes de hoy, sin pasar de ese
 * límite. {@code faltan}: cuántos hay que contestar para abrir otra píldora nueva; 0 si no frena.
 */
public record BandejaDTO(int limite, int pendientes, int atrasados, int faltan, List<RetoBandejaDTO> retos) {}
