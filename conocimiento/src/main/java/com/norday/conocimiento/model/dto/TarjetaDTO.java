package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.PildoraTarjeta;

/**
 * {@code tipo}: un TipoTarjeta. {@code visualSvg} y {@code visualAnimado} (el
 * JSON de Lottie, como texto): null si no lleva.
 */
public record TarjetaDTO(int orden, String tipo, String texto, String visualSvg, String visualAnimado) {

    public static TarjetaDTO de(PildoraTarjeta tarjeta) {
        return new TarjetaDTO(tarjeta.getOrden(), tarjeta.getTipo().name(), tarjeta.getTexto(),
                tarjeta.getVisualSvg(), tarjeta.getVisualAnimado());
    }
}
