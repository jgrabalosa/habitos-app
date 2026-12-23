package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.UsuarioTemario;

import java.util.List;

public interface IUsuarioTemarioDAO {

    /** Lo de cada subtema que ha tocado, con el subtema cargado. Los demás no tienen fila. */
    List<UsuarioTemario> findByUsuario(int usuarioId);

    /**
     * Los que tienen medallas guardadas de un subtema y les falta algún logro de
     * esas medallas ({@code CONO_SUBTEMA_<id>_…}, ver LogrosSubtemas).
     */
    List<Integer> findUsuariosConMedallasSinLogro();

    void save(UsuarioTemario usuarioTemario);

    void update(UsuarioTemario usuarioTemario);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);
}
