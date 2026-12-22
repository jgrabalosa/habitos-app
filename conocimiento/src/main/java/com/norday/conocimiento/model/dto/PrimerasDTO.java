package com.norday.conocimiento.model.dto;

import java.util.List;

/** Hasta tres portadas, una por rama. La lista siempre está presente, aunque vacía. */
public record PrimerasDTO(List<PrimeraDTO> pildoras) {}
