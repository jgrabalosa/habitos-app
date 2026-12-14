package com.norday.habitos.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;

public enum Frecuencia {
    DIARIO,
    SEMANAL;

    /**
     * Rango [desde, hasta] del periodo actual de esta frecuencia, en la zona
     * del usuario. DIARIO = hoy; SEMANAL = semana natural (lunes a domingo).
     * Única fuente de verdad: añadir MENSUAL = añadir su caso aquí.
     *
     * La zona es obligatoria a propósito: ya no hay una medianoche, hay
     * veinticuatro, y el servidor no sabe cuál es la de este usuario.
     */
    public LocalDate[] rangoPeriodoActual(ZoneId zona) {
        return rangoPeriodo(LocalDate.now(zona));
    }

    /** Rango del periodo que contiene la fecha indicada. */
    public LocalDate[] rangoPeriodo(LocalDate fecha) {
        return switch (this) {
            case SEMANAL -> {
                LocalDate lunes = fecha.with(DayOfWeek.MONDAY);
                yield new LocalDate[]{lunes, lunes.plusDays(6)};
            }
            case DIARIO -> new LocalDate[]{fecha, fecha};
        };
    }

    /**
     * Cuántos días dura un periodo. El ritmo se define en tiempo real —sus
     * semividas van en días— para que un hábito diario y uno semanal se
     * comporten igual.
     */
    public int diasDelPeriodo() {
        return switch (this) {
            case SEMANAL -> 7;
            case DIARIO -> 1;
        };
    }
}
