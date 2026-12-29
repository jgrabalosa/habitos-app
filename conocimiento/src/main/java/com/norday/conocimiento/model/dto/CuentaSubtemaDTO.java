package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.service.SubtemasService.Subtema;

/** «Estoicismo 3/12»: las leídas y todas las activas del subtema, también las que aún no le salen. */
public record CuentaSubtemaDTO(int id, String titulo, int leidas, int total) {

    public static CuentaSubtemaDTO de(Subtema subtema) {
        return new CuentaSubtemaDTO(subtema.id(), subtema.temario().getTitulo(), subtema.leidas(), subtema.total());
    }
}
