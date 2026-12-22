package com.norday.conocimiento.model;

import java.util.List;

/**
 * Un nivel de una ruta para un usuario. {@code faltan}: cuántas píldoras más
 * del nivel anterior tiene que hacer para abrirlo; 0 si está abierto.
 */
public record NivelRuta(int nivel, boolean abierto, int faltan, int hechas, int total, List<Pildora> pildoras) {}
