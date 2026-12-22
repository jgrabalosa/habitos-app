package com.norday.conocimiento.model.dto;

import java.util.List;

/** Un reto de la bandeja. {@code leidaEl}: el último día en que leyó la píldora (yyyy-MM-dd), o null. */
public record RetoBandejaDTO(int id, String enunciado, List<String> opciones, PildoraMinimaDTO pildora,
                             String leidaEl) {}
