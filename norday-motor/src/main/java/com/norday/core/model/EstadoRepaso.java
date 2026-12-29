package com.norday.core.model;

/**
 * Lo que FSRS recuerda de algo que se repasa: la estabilidad (días hasta que
 * la probabilidad de recordarlo baja al 90 %) y la dificultad (de 1 a 10).
 */
public record EstadoRepaso(double estabilidad, double dificultad) {}
