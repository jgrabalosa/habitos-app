package com.norday.conocimiento.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

import static com.norday.conocimiento.model.ParametrosConocimiento.DIAS_POR_PROTECTOR;
import static com.norday.conocimiento.model.ParametrosConocimiento.DIAS_PRIMER_PROTECTOR;
import static com.norday.conocimiento.model.ParametrosConocimiento.MAXIMO_PROTECTORES;

/**
 * La racha con protector, sacada solo de los días con actividad: no se guarda
 * nada, así que una lectura que llega tarde rellena su hueco sola.
 */
public final class CalculoRacha {

    private CalculoRacha() {}

    /**
     * {@code protegidaAyer}: ayer no hizo nada y la salvó un protector.
     * {@code mejor}: la más larga que ha tenido, para los logros.
     */
    public record Racha(int dias, boolean hoyCuenta, int protectores, boolean protegidaAyer, int mejor) {}

    /**
     * Recorre los días del más antiguo a {@code hoy}. Uno con actividad suma;
     * uno sin ella gasta un protector o, si no quedan, la racha vuelve a 0. Hoy
     * sin actividad aún no es un hueco. Los días posteriores a hoy no cuentan
     * (pasa al cambiar de zona horaria).
     */
    public static Racha calcular(Set<LocalDate> dias, LocalDate hoy) {
        int racha = 0;
        int protectores = 0;
        int mejor = 0;
        boolean protegidaAyer = false;
        LocalDate primero = dias.isEmpty() ? hoy : Collections.min(dias);
        for (LocalDate dia = primero; !dia.isAfter(hoy); dia = dia.plusDays(1)) {
            if (dias.contains(dia)) {
                racha++;
                mejor = Math.max(mejor, racha);
                if (racha == DIAS_PRIMER_PROTECTOR || racha % DIAS_POR_PROTECTOR == 0) {
                    protectores = Math.min(MAXIMO_PROTECTORES, protectores + 1);
                }
            } else if (dia.isBefore(hoy)) {
                if (protectores > 0) {
                    protectores--;
                    protegidaAyer = dia.equals(hoy.minusDays(1));
                } else {
                    racha = 0;
                }
            }
        }
        return new Racha(racha, dias.contains(hoy), protectores, protegidaAyer, mejor);
    }

    /**
     * Si alguna vez ha vuelto tras {@code diasFuera} días enteros o más sin
     * actividad. Los días posteriores a hoy no cuentan, como en la racha.
     */
    public static boolean haVuelto(Set<LocalDate> dias, LocalDate hoy, int diasFuera) {
        LocalDate anterior = null;
        for (LocalDate dia : new TreeSet<>(dias)) {
            if (dia.isAfter(hoy)) break;
            if (anterior != null && ChronoUnit.DAYS.between(anterior, dia) > diasFuera) return true;
            anterior = dia;
        }
        return false;
    }
}
