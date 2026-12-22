package com.norday.conocimiento.model.dto;

import java.util.List;

public record RutaDetalleDTO(int id, String codigo, String titulo, String descripcion, int ramaId, int hechas,
                             int total, String portadaSvg, List<NivelDTO> niveles) {}
