package com.norday.gamificacion.model.dto;

/**
 * Por dónde va el usuario en una serie de logros. {@code medalla} es la del
 * escalón más alto que tiene conseguido (null si ninguno); {@code siguiente},
 * el primer escalón que le falta (null si los tiene todos). {@code nombre} es
 * null en las series que el cliente ya sabe nombrar.
 */
public record ProgresoSerieDTO(String serie, String nombre, String app, int valor, String medalla,
                               Siguiente siguiente) {

    /** {@code faltan} es null en las series que no se miden en números (el ritmo). */
    public record Siguiente(String codigo, int escalon, String medalla, Integer faltan) {}
}
