package com.norday.habitos.service;

import com.norday.core.service.ZonaUsuarioService;
import com.norday.habitos.model.Habito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * El día del usuario dueño de un hábito: su zona y su "hoy".
 *
 * Única lectura del reloj para completar, deshacer, poner al día el objetivo
 * y los destinos de minutos: así los tests pueden fijar el día sin depender
 * de cuándo se ejecuten. Con el límite de la semana en curso, un test de
 * fecha pasada es imposible de escribir contra el reloj real: los lunes no
 * existe ninguna fecha pasada válida.
 */
@Service
public class DiaUsuario {

    @Autowired
    private ZonaUsuarioService zonaUsuarioService;

    /** La zona del dueño del hábito (la de por defecto si no tiene). */
    public ZoneId zonaDe(Habito habito) {
        return zonaUsuarioService.zonaDe(habito != null ? habito.getPropietario() : null);
    }

    /** El "hoy" del hábito, en la zona de su dueño. */
    public LocalDate hoyDe(Habito habito) {
        return LocalDate.now(zonaDe(habito));
    }
}
