package com.norday.conocimiento.config;

import com.norday.core.service.ProveedorMensajes;
import org.springframework.stereotype.Component;

/** Textos de Norday Conocimiento: los errores y sus motivos de rechazo. */
@Component
public class MensajesConocimiento implements ProveedorMensajes {

    @Override
    public String basename() {
        return "mensajes/conocimiento";
    }
}
