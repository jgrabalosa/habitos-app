package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.TipoTarjeta;

import java.util.List;
import java.util.stream.Collectors;

/** Lo que el importador saca de las tarjetas de una píldora: el texto unido y si han cambiado. */
final class TextoPildora {

    private TextoPildora() {}

    /**
     * Para {@code pildora.contenido_completo}: las de contenido y la final,
     * separadas por una línea en blanco, con el antetítulo y el titular como
     * una línea más, sin sus #. Ni la pregunta ni lo de Nori.
     */
    static String completo(List<TarjetaLeida> tarjetas) {
        return tarjetas.stream()
                .filter(t -> t.tipo() == TipoTarjeta.CONTENIDO || t.tipo() == TipoTarjeta.FINAL)
                .map(t -> t.texto().replaceAll("(?m)^#{2,3} +", ""))
                .collect(Collectors.joining("\n\n"));
    }

    /** Si lo guardado, por orden, es lo mismo que lo leído: tipo, texto, dibujo y animación. */
    static boolean iguales(List<PildoraTarjeta> guardadas, List<TarjetaLeida> leidas) {
        return guardadas.stream()
                .map(t -> new TarjetaLeida(t.getTipo(), t.getTexto(), t.getVisualSvg(), t.getVisualAnimado()))
                .toList()
                .equals(leidas);
    }
}
