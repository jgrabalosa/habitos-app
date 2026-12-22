package com.norday.conocimiento.model.dto;

/** Todo lo que pinta la pestaña Hoy, en una sola respuesta. Los null salen en el JSON. */
public record HoyConocimientoDTO(PildoraResumenDTO siguiente, String portadaSvg, String motivo,
                                 BandejaMinimaDTO bandeja, RachaDTO racha, RutaEnCursoDTO rutaEnCurso,
                                 int hechasHoy) {}
