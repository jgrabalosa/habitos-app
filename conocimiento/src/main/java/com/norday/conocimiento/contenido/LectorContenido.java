package com.norday.conocimiento.contenido;

import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * Lee la carpeta de contenido de Norday Conocimiento y la valida entera, sin
 * tocar la base de datos. Reúne todos los problemas de una vez; con algún
 * ERROR lanza {@link ContenidoInvalidoException}. Es solo lectura: repetirlo,
 * o lanzarlo dos veces a la vez, da lo mismo (cada llamada lleva su estado).
 * El formato, en {@code docs/funcionamiento/contenido-conocimiento.md}.
 */
@Component
public class LectorContenido {

    public ContenidoLeido leer(Path carpeta) {
        return new LecturaContenido(carpeta).leer();
    }
}
