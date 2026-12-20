package com.norday.enfoque.model.dto;

/**
 * El cuerpo de PUT /api/enfoque/sesiones/{clave}/categoria (D-125, F15):
 * la categoría nueva de una sesión sin hábito. Aquí un null no es «sin
 * cambio»: es «Sin categoría», y la app lo manda explícito
 * ({@code {"categoriaId": null}}). Sin cuerpo, 400.
 *
 * @param categoriaId una global o una propia sin archivar, o null
 */
public record PeticionCategoriaDTO(Long categoriaId) {}
