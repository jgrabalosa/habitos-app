package com.norday.conocimiento.contenido;

import java.util.List;

/** Todo lo que hay en la carpeta, ya validado; {@code avisos} son los problemas que no paran. */
public record ContenidoLeido(List<RamaLeida> ramas, List<FuenteLeida> fuentes, List<RutaLeida> rutas,
                             List<PildoraLeida> pildoras, List<Problema> avisos) {}
