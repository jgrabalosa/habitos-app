package com.norday.conocimiento.service;

import com.norday.core.exception.PeticionInvalidaException;

/** Un 400 con su motivo (MotivosConocimiento): la petición no vale y repetirla no cambia nada. */
public class PeticionConocimientoException extends PeticionInvalidaException {

    private final String motivo;

    public PeticionConocimientoException(String motivo, String mensaje) {
        super(mensaje);
        this.motivo = motivo;
    }

    public String motivo() { return motivo; }
}
