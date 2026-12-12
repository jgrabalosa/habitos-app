package com.norday.enfoque.repository;

import com.norday.enfoque.model.EtiquetaEnfoque;

import java.util.List;

public interface IEtiquetaEnfoqueDAO {

    /** La etiqueta con ese id si es del usuario (archivada o no); null si no existe o es de otro. */
    EtiquetaEnfoque findDelUsuario(int usuarioId, int id);

    /** Las no archivadas del usuario, por orden y por id. */
    List<EtiquetaEnfoque> activas(int usuarioId);

    /** Todas las del usuario, también las archivadas, por id (exportación). */
    List<EtiquetaEnfoque> todas(int usuarioId);

    int contarActivas(int usuarioId);

    /**
     * ¿Tiene el usuario otra etiqueta no archivada con ese nombre, sin
     * distinguir mayúsculas? {@code excepto} es la que se está renombrando
     * (0 al crear).
     */
    boolean existeNombre(int usuarioId, String nombre, int excepto);

    /** El orden más alto de las no archivadas del usuario; -1 si no tiene. */
    int ordenMaximo(int usuarioId);

    EtiquetaEnfoque guardar(EtiquetaEnfoque etiqueta);

    void deleteByUsuario(int usuarioId);
}
