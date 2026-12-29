package com.norday.conocimiento.model.dto;

/** El aviso diario tal como queda: {@code hora} en HH:mm, la local del usuario. */
public record AvisoDTO(boolean activo, String hora) {}
