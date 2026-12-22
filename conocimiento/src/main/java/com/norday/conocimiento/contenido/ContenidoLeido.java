package com.norday.conocimiento.contenido;

import java.util.List;
import java.util.Set;

/**
 * Todo lo que hay en la carpeta, ya validado; {@code avisos} son los problemas que no paran.
 * {@code codigosEnBorrador}: los {@code codigo} de todas las píldoras en {@code estado: borrador}, también
 * las que tienen problemas y por eso no están en {@code pildoras}: quien carga no debe retirarlas.
 */
public record ContenidoLeido(List<RamaLeida> ramas, List<FuenteLeida> fuentes, List<RutaLeida> rutas,
                             List<PildoraLeida> pildoras, Set<String> codigosEnBorrador, List<Problema> avisos) {}
