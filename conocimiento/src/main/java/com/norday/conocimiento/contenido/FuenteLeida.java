package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.TipoFuente;

/** Una fuente de fuentes/, ya leída. */
public record FuenteLeida(String codigo, TipoFuente tipo, String titulo, String autor, Integer anio, String url,
                          String licencia) {}
