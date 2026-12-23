package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.CalculoRacha.Racha;

public record RachaDTO(int dias, boolean hoyCuenta, int protectores, boolean protegidaAyer) {

    public static RachaDTO de(Racha racha) {
        return new RachaDTO(racha.dias(), racha.hoyCuenta(), racha.protectores(), racha.protegidaAyer());
    }
}
