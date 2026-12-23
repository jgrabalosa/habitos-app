package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.UsuarioTemario;

import java.util.List;

public interface IUsuarioTemarioDAO {

    /** Lo de cada subtema que ha tocado, con el subtema cargado. Los demás no tienen fila. */
    List<UsuarioTemario> findByUsuario(int usuarioId);

    void save(UsuarioTemario usuarioTemario);

    void update(UsuarioTemario usuarioTemario);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);
}
