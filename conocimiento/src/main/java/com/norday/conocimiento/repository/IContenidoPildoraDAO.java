package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Lo que cuelga de una píldora y solo se lee al abrirla, siempre en su orden. */
public interface IContenidoPildoraDAO {

    List<PildoraTarjeta> findTarjetas(int pildoraId);

    /** El dibujo de la tarjeta de apertura; null si no hay apertura o no lleva dibujo. */
    String findPortadaSvg(int pildoraId);

    /**
     * Por id de ruta, el dibujo de portada de su primera píldora activa que lo tenga, en el orden de
     * la ruta. Una ruta sin ninguno no sale. En una sola consulta para todas.
     */
    Map<Integer, String> findPortadasDeRutas(Collection<Integer> temarioIds);

    /** Con la fuente cargada. */
    List<PildoraFuente> findFuentes(int pildoraId);

    List<PildoraAutor> findAutores(int pildoraId);
}
