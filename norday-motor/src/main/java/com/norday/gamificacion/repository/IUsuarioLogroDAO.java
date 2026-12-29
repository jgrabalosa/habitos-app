package com.norday.gamificacion.repository;

import com.norday.core.model.Usuario;
import com.norday.gamificacion.model.UsuarioLogro;
import java.util.List;

public interface IUsuarioLogroDAO {
    void save(UsuarioLogro usuarioLogro);
    void deleteByUsuario(int usuarioId);
    UsuarioLogro findById(int id);
    List<UsuarioLogro> findByUsuario(Usuario usuario);

    /** Solo los códigos de sus logros, del primero que consiguió al último: una consulta, sin cargar los logros. */
    List<String> findCodigos(int usuarioId);

    boolean existePorUsuarioYLogro(int usuarioId, int logroId);

    /** Retira un logro concreto. Lo usa el deshacer de hábitos. */
    void deleteByUsuarioYLogro(int usuarioId, int logroId);
}