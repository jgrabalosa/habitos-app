package com.norday.conocimiento.model.dto;

import java.util.List;

/**
 * Lo que ha pasado al terminar una píldora. {@code retosProgramados}: los que
 * irán a la bandeja, sin contar el inmediato. {@code diasRetos}: a cuántos días
 * de la lectura vuelve cada uno.
 *
 * {@code subtema}: cómo va ahora («Estoicismo 4/12»); null si la píldora no
 * tiene o se ha retirado. {@code medallas}: los cuartos ganados con esta
 * lectura, de 1 a 4; {@code logrosMedallas}, sus códigos de logro, uno por cada
 * una. {@code hanSalido}: si con ella salen píldoras nuevas.
 */
public record RespuestaLecturaDTO(PremioDTO premio, RetoDTO retoInmediato, int retosProgramados,
                                  List<Integer> diasRetos, String estado, CuentaSubtemaDTO subtema,
                                  List<Integer> medallas, List<String> logrosMedallas, boolean hanSalido,
                                  RachaDTO racha) {}
