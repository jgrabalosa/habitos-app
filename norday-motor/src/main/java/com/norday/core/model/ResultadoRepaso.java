package com.norday.core.model;

/** El estado después de un repaso y cuántos días faltan para el siguiente (de 1 a 180). */
public record ResultadoRepaso(EstadoRepaso estado, int dias) {}
