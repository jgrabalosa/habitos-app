package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.Fuente;

/** {@code tipo}: LIBRO, PAPER o DOMINIO_PUBLICO. */
public record FuenteDTO(String titulo, String autor, Integer anio, String url, String tipo) {

    public static FuenteDTO de(Fuente fuente) {
        return new FuenteDTO(fuente.getTitulo(), fuente.getAutor(), fuente.getAnio(), fuente.getUrl(),
                fuente.getTipo().name());
    }
}
