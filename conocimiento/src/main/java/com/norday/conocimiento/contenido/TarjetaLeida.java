package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.TipoTarjeta;

/** Una tarjeta ya leída: su texto tal cual y, enteros, su dibujo y su animación (null si no lleva). */
public record TarjetaLeida(TipoTarjeta tipo, String texto, String visualSvg, String visualAnimado) {}
