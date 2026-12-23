package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.core.model.Usuario;
import java.util.Collection;
import java.util.List;

public interface IPildoraDAO {

    Pildora findById(int id);

    /**
     * Píldoras activas de una categoría que el usuario aún no ha leído.
     *
     * Deja pasar a propósito las que descartó: la reaparición (3 strikes y
     * las 10 interacciones de espera) se decide en Java, en el servicio, con
     * datos que esta consulta no tiene por qué conocer.
     */
    List<Pildora> findActivasElegibles(Usuario usuario, int categoriaId);

    /** La relación marcada como principal, para saber a qué categoría sumar afinidad. */
    PildoraCategoria findCategoriaPrincipal(int pildoraId);

    List<Categoria> findCategorias(int pildoraId);

    /** Las píldoras activas de una ruta, por nivel y por su orden. Con la ruta cargada. */
    List<Pildora> findActivasDeRuta(int temarioId);

    /** Las de todas las rutas activas: por ruta, nivel y orden. Con la ruta cargada. */
    List<Pildora> findActivasConRuta();

    /**
     * Las que ha leído y ya no se publican (la píldora o su ruta, retiradas),
     * por el orden de su ruta. Con la ruta y su rama cargadas.
     */
    List<Pildora> findLeidasRetiradas(int usuarioId);

    /** La rama principal de cada una de esas píldoras, con la categoría cargada. */
    List<PildoraCategoria> findPrincipales(Collection<Integer> pildoraIds);

    /**
     * Las siguientes por empezar: activas, de nivel 1, con su rama principal en
     * QUIERE, sin leer y sin descartar. Por orden de rama, de ruta (las
     * sueltas, al final) y de píldora; como mucho {@code limite}.
     */
    List<Pildora> findNuevasDeNivelUno(int usuarioId, int limite);
}
