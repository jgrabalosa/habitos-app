package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import java.util.Collection;
import java.util.List;

public interface IPildoraDAO {

    Pildora findById(int id);

    /** Las de todas las rutas activas: por ruta, nivel y orden. Con la ruta cargada. */
    List<Pildora> findActivasConRuta();

    /**
     * Las que ha leído y ya no se publican (la píldora o su ruta, retiradas),
     * por el orden de su ruta. Con la ruta y su rama cargadas.
     */
    List<Pildora> findLeidasRetiradas(int usuarioId);

    /** La rama principal de cada una de esas píldoras, con la categoría cargada. */
    List<PildoraCategoria> findPrincipales(Collection<Integer> pildoraIds);

}
