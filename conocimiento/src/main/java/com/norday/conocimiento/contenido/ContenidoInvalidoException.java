package com.norday.conocimiento.contenido;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** El contenido tiene algún ERROR. Lleva todos los problemas, errores y avisos, los errores primero. */
public class ContenidoInvalidoException extends RuntimeException {

    private final List<Problema> problemas;

    public ContenidoInvalidoException(List<Problema> problemas) {
        super(mensaje(ordenados(problemas)));
        this.problemas = ordenados(problemas);
    }

    public List<Problema> problemas() {
        return problemas;
    }

    /** Errores primero; dentro de cada gravedad, el orden en que se encontraron. */
    private static List<Problema> ordenados(List<Problema> problemas) {
        return problemas.stream().sorted(Comparator.comparing(Problema::gravedad)).toList();
    }

    private static String mensaje(List<Problema> problemas) {
        return problemas.stream().map(Problema::toString).collect(Collectors.joining("\n"));
    }
}
