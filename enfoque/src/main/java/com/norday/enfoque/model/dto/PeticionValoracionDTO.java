package com.norday.enfoque.model.dto;

/**
 * El cuerpo de PUT /api/enfoque/sesiones/{clave}/valoracion (V50, D-122):
 * cómo fue la sesión, como el «¿Cómo te ha ido?» de Norday Habits. Sustituye
 * lo que hubiera: un null quita la valoración o la nota.
 *
 * @param valoracion de 1 a 5, o null
 * @param nota       hasta 500 caracteres, o null (vacía o solo espacios es null)
 */
public record PeticionValoracionDTO(Integer valoracion, String nota) {}
