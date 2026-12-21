package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.Temario;
import java.util.List;

/** Las rutas de la app: en la base y en el código se llaman temarios. */
public interface ITemarioDAO {

    /** El temario, activo o no, con su rama cargada; null si no existe. */
    Temario findById(int id);

    /** Los activos, por orden de rama y de temario, con la rama cargada. {@code ramaId} null = todos. */
    List<Temario> findActivos(Integer ramaId);
}
