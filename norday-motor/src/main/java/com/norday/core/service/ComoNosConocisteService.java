package com.norday.core.service;

import com.norday.core.exception.PeticionInvalidaException;
import com.norday.core.model.AppNorday;
import com.norday.core.model.OpcionComoConocio;
import com.norday.core.model.RespuestaComoConocio;
import com.norday.core.repository.IRespuestaComoConocioDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * «¿Cómo nos conociste?» (D-132): guarda la respuesta suelta, sin el usuario,
 * con la app de la cabecera X-Norday-App y la fecha en UTC. Que cada persona
 * conteste una sola vez lo lleva la app (una marca en el móvil): el servidor
 * no puede saberlo, porque no guarda quién contesta.
 *
 * No concede nada, así que no bloquea al usuario.
 *
 * Motor: no conoce ningún concepto de dominio.
 */
@Service
public class ComoNosConocisteService {

    @Autowired
    private IRespuestaComoConocioDAO dao;

    public void registrar(String codigoOpcion, String cabeceraApp) {
        registrar(codigoOpcion, cabeceraApp, Instant.now());
    }

    /** Público solo para poder probar la fecha sin tocar el reloj. */
    public void registrar(String codigoOpcion, String cabeceraApp, Instant ahora) {
        OpcionComoConocio opcion = OpcionComoConocio.deCodigo(codigoOpcion);
        if (opcion == null) {
            throw new PeticionInvalidaException("Esa respuesta no está en la lista");
        }
        String app = AppNorday.deCabecera(cabeceraApp);
        if (app == null) {
            throw new PeticionInvalidaException("App desconocida");
        }
        dao.guardar(new RespuestaComoConocio(opcion.name(), app,
                LocalDateTime.ofInstant(ahora, ZoneOffset.UTC)));
    }
}
