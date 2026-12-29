package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.service.PremioConocimientoService.Premio;

import java.util.List;

/** Lo que ha pagado una lectura o una respuesta, igual que en Norday Focus. */
public record PremioDTO(int monedas, int xp, List<String> logros, boolean topeAlcanzado) {

    public static PremioDTO de(Premio premio) {
        return new PremioDTO(premio.monedas(), premio.xp(), premio.logros(), premio.topeAlcanzado());
    }
}
