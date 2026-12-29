package com.norday.conocimiento.model.dto;

import java.util.List;

/** Los ids de los subtemas que no quiere en Match; los demás quedan encendidos. */
public record PeticionTemasDTO(List<Integer> apagados) {}
