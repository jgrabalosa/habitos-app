package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Lo que cuelga de una píldora y solo se lee al abrirla, siempre en su orden. */
public interface IContenidoPildoraDAO {

    List<PildoraTarjeta> findTarjetas(int pildoraId);

    /** Por id de píldora, el dibujo de su apertura. La que no lo tenga no sale. En una sola consulta. */
    Map<Integer, String> findPortadas(Collection<Integer> pildoraIds);

    /** Por id de píldora, su primera fuente: el libro que se enseña en Match. En una sola consulta. */
    Map<Integer, Fuente> findPrimerasFuentes(Collection<Integer> pildoraIds);

    /** Con la fuente cargada. */
    List<PildoraFuente> findFuentes(int pildoraId);

    List<PildoraAutor> findAutores(int pildoraId);
}
