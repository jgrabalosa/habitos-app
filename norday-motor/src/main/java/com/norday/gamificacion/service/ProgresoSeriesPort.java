package com.norday.gamificacion.service;

import java.util.Map;

/**
 * Por dónde va el usuario en cada serie de logros de una app (T-121c). El motor
 * no sabe qué mide cada serie —días de un mismo ejercicio, horas de enfoque, lo
 * que cada app decida—: pregunta el valor de cada una y lo compara con los
 * escalones del catálogo ({@code logro.serie}, {@code logro.escalon}).
 *
 * Se pregunta en el momento y no se guarda: el valor tiene que salir de la
 * misma cuenta que usa la app para otorgar el logro, así que cada app la saca a
 * un método compartido y los dos caminos no pueden contar distinto.
 *
 * Cada app del ecosistema con series la implementa; ProgresoLogrosService junta
 * las de las apps que el usuario usa.
 */
public interface ProgresoSeriesPort {

    /** El appId de la app (AppNorday), el mismo de {@code usuario_app}. */
    String app();

    /**
     * El valor de hoy del usuario en cada serie de la app, por nombre de serie.
     * El orden del mapa es el orden en que se presentan las series, de modo que
     * conviene devolver un mapa que lo conserve. Una serie sin nada hecho vale
     * 0, no falta.
     */
    Map<String, Integer> valores(int usuarioId);

    /**
     * Cómo se llaman las series que el cliente no puede conocer, porque dependen
     * del contenido de la app: por código de serie. Las de siempre no van aquí:
     * su nombre lo pone, traducido, quien las pinta.
     */
    default Map<String, String> nombres() {
        return Map.of();
    }
}
