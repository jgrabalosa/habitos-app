package com.norday.conocimiento.model.dto;

/** Lo que manda la app al terminar una píldora. {@code leidaUtc}: cuándo la terminó, ISO-8601 en UTC. */
public record PeticionLecturaDTO(String clave, Integer pildoraId, String leidaUtc) {}
