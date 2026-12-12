package com.norday.enfoque.model.dto;

/**
 * El cuerpo de POST /api/enfoque/sesiones, tal como llega. Los textos se
 * validan en el servicio, para responder con un 400 traducido en vez del
 * genérico de Jackson.
 *
 * @param clave               UUID que la app genera al empezar la sesión
 * @param inicioUtc           instante de inicio, ISO-8601 (ej. 2026-11-15T09:00:00Z)
 * @param duracionSeg         segundos que duró la sesión
 * @param duracionObjetivoMin minutos que se eligieron al empezar (10–120, de 5 en 5)
 * @param estado              COMPLETADA, TERMINADA o PERDIDA
 * @param destino             a dónde van los minutos; null = sin destino
 * @param etiqueta            el id de una etiqueta propia de Focus (T-216a); null = sin etiqueta.
 *                            Con destino y etiqueta a la vez, 400. La APK que no lo manda sigue igual.
 */
public record PeticionSesionDTO(String clave, String inicioUtc, Integer duracionSeg, Integer duracionObjetivoMin,
                                String estado, DestinoDTO destino, Long etiqueta) {

    /** Sin etiqueta: el cuerpo de antes de T-216a. */
    public PeticionSesionDTO(String clave, String inicioUtc, Integer duracionSeg, Integer duracionObjetivoMin,
                             String estado, DestinoDTO destino) {
        this(clave, inicioUtc, duracionSeg, duracionObjetivoMin, estado, destino, null);
    }

    /** El destino elegido: su tipo (ej. "habito") y su id. */
    public record DestinoDTO(String tipo, Long id) {}
}
