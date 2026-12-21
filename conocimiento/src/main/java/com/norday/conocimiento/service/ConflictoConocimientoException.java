package com.norday.conocimiento.service;

import com.norday.core.exception.ConflictoException;

import java.util.Map;

/** Un 409 con su motivo (MotivosConocimiento) y, si hacen falta, datos para la app. */
public class ConflictoConocimientoException extends ConflictoException {

    private final String motivo;
    private final Map<String, Object> datos;

    public ConflictoConocimientoException(String motivo, String mensaje) {
        this(motivo, mensaje, Map.of());
    }

    public ConflictoConocimientoException(String motivo, String mensaje, Map<String, Object> datos) {
        super(mensaje);
        this.motivo = motivo;
        this.datos = datos;
    }

    public String motivo() { return motivo; }

    public Map<String, Object> datos() { return datos; }
}
