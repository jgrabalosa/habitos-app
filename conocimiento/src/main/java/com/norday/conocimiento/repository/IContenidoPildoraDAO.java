package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import java.util.List;

/** Lo que cuelga de una píldora y solo se lee al abrirla, siempre en su orden. */
public interface IContenidoPildoraDAO {

    List<PildoraTarjeta> findTarjetas(int pildoraId);

    /** El dibujo de la tarjeta de apertura; null si no hay apertura o no lleva dibujo. */
    String findPortadaSvg(int pildoraId);

    /** Con la fuente cargada. */
    List<PildoraFuente> findFuentes(int pildoraId);

    List<PildoraAutor> findAutores(int pildoraId);
}
