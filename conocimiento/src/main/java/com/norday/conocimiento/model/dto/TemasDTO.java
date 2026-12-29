package com.norday.conocimiento.model.dto;

import java.util.List;

/**
 * «Tus temas». {@code nuevo}: aún no ha elegido temas ni ha leído nada en esta
 * app (la app enseña la elección). {@code retosActivos}: si la app enseña lo de
 * los retos (InterruptorRetos).
 */
public record TemasDTO(boolean nuevo, boolean retosActivos, List<TemaDTO> temas) {}
