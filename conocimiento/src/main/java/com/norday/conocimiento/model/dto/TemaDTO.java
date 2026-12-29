package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.Categoria;

import java.util.List;

/** Un tema (en la base, categoria_conocimiento) con sus subtemas, en su orden. */
public record TemaDTO(int id, String codigo, String nombre, String descripcion, String icono, String color,
                      List<SubtemaDTO> subtemas) {

    public static TemaDTO de(Categoria tema, List<SubtemaDTO> subtemas) {
        return new TemaDTO(tema.getCategoriaId(), tema.getCodigo(), tema.getNombre(), tema.getDescripcion(),
                tema.getIcono(), tema.getColor(), subtemas);
    }
}
