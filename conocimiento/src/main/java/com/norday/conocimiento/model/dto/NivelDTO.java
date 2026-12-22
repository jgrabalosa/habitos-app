package com.norday.conocimiento.model.dto;

import java.util.List;

public record NivelDTO(int nivel, boolean abierto, int faltan, int hechas, int total,
                       List<PildoraResumenDTO> pildoras) {}
