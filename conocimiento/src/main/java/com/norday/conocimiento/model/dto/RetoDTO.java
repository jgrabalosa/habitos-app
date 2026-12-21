package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.Reto;

import java.util.List;

/** Un reto para contestar. Sin la correcta ni la explicación: eso llega al responder. */
public record RetoDTO(int id, String enunciado, List<String> opciones) {

    /** Null si {@code reto} es null. Dentro de la transacción: las opciones se cargan aquí. */
    public static RetoDTO de(Reto reto) {
        return reto == null ? null
                : new RetoDTO(reto.getRetoId(), reto.getEnunciado(), List.copyOf(reto.getOpciones()));
    }
}
