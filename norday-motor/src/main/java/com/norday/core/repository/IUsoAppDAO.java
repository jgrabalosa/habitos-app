package com.norday.core.repository;

import com.norday.core.model.UsoApp;

import java.time.LocalDate;
import java.util.List;

public interface IUsoAppDAO {

    /**
     * Anota que el usuario usó la app ese día: crea la fila con primer y último
     * uso iguales, o sube el último uso si ya existe (el primero no se toca).
     */
    void anotar(int usuarioId, String app, LocalDate hoy);

    /** Las apps del usuario, de la más antigua a la más reciente. */
    List<UsoApp> findByUsuario(int usuarioId);

    void deleteByUsuario(int usuarioId);
}
