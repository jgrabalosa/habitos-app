package com.norday.conocimiento.contenido;

/**
 * Algo que está mal, o que conviene mirar, en un fichero del contenido.
 * {@code fichero} es relativo a la carpeta y va con {@code /}; {@code campo},
 * p. ej. {@code retos[1].correcta} o {@code tarjeta 4}, o null si es el
 * fichero entero. Son textos para quien publica: no van a los bundles.
 */
public record Problema(Gravedad gravedad, String fichero, String campo, String mensaje) {

    @Override
    public String toString() {
        return gravedad + " " + fichero + (campo == null ? "" : " · " + campo) + " · " + mensaje;
    }
}
