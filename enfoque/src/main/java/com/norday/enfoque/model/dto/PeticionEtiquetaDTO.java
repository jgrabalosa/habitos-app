package com.norday.enfoque.model.dto;

/**
 * El cuerpo de POST y PUT /api/enfoque/etiquetas. Al crear hacen falta nombre
 * y color; al cambiar, un {@code null} es «sin cambio». Se valida en el
 * servicio, para responder con un 400 traducido.
 *
 * @param nombre de 1 a 24 caracteres, sin contar los espacios de los lados
 * @param color  lavanda, menta, coral, sol, cielo o rosa
 * @param orden  la posición en la lista (0 o más); solo al cambiar
 */
public record PeticionEtiquetaDTO(String nombre, String color, Integer orden) {}
