package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.Reto;
import java.util.List;
import java.util.Set;

public interface IRetoDAO {

    /** El reto, activo o no, con su píldora cargada; null si no existe. */
    Reto findById(int id);

    List<Reto> findActivosDePildora(int pildoraId);

    /** El reto inmediato activo de la píldora; null si no tiene. */
    Reto findInmediatoActivo(int pildoraId);

    /** Los ids de las píldoras con reto inmediato activo. */
    Set<Integer> findPildorasConInmediatoActivo();
}
