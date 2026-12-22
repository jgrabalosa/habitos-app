package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.Categoria;

public record RamaDTO(int id, String codigo, String nombre, String icono, String color) {

    /** Null si {@code categoria} es null. */
    public static RamaDTO de(Categoria categoria) {
        return categoria == null ? null : new RamaDTO(categoria.getCategoriaId(), categoria.getCodigo(),
                categoria.getNombre(), categoria.getIcono(), categoria.getColor());
    }
}
