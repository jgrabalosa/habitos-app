package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.Pildora;

import java.util.List;

/**
 * Una píldora abierta: los campos del resumen, a la misma altura, y todo lo
 * que hace falta para leerla sin volver a pedir nada. {@code retoInmediato}:
 * null si no tiene o si ya lo ha contestado.
 */
public record PildoraDetalleDTO(int id, String titulo, String gancho, int nivel, Integer minutos, String imagenUrl,
                                RamaDTO rama, RutaMinimaDTO ruta, String estado, boolean guardada,
                                int version,
                                String tipo, List<TarjetaDTO> tarjetas, List<FuenteDTO> fuentes,
                                List<String> autores, String audioUrl, Integer audioSegundos, boolean leida,
                                RetoDTO retoInmediato) {

    public static PildoraDetalleDTO de(PildoraResumenDTO r, Pildora pildora, List<TarjetaDTO> tarjetas,
                                       List<FuenteDTO> fuentes, List<String> autores, boolean leida,
                                       RetoDTO retoInmediato) {
        return new PildoraDetalleDTO(r.id(), r.titulo(), r.gancho(), r.nivel(), r.minutos(), r.imagenUrl(),
                r.rama(), r.ruta(), r.estado(), r.guardada(), r.version(), pildora.getTipo().name(), tarjetas, fuentes, autores,
                pildora.getAudioUrl(), pildora.getAudioSegundos(), leida, retoInmediato);
    }
}
