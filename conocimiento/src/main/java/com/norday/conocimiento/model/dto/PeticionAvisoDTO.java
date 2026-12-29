package com.norday.conocimiento.model.dto;

/** Lo que cambia el usuario del aviso: un campo que falta o es null se queda como estaba. */
public record PeticionAvisoDTO(Boolean activo, String hora) {}
