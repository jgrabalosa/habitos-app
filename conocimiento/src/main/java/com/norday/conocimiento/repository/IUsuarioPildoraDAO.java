package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.FiltroColeccion;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.core.model.Usuario;
import java.time.LocalDateTime;
import java.util.List;

public interface IUsuarioPildoraDAO {

    /** Puede devolver null: el par usuario-píldora solo existe tras la primera interacción. */
    UsuarioPildora findByUsuarioYPildora(Usuario usuario, int pildoraId);

    void save(UsuarioPildora usuarioPildora);
    void update(UsuarioPildora usuarioPildora);

    /** Cuántas píldoras ha tocado el usuario después de un instante dado. */
    long contarInteraccionesDesde(Usuario usuario, LocalDateTime fecha);

    /**
     * La biblioteca: lo que el usuario ha leído y lo que ha guardado, de lo
     * último que tocó a lo más antiguo. Los dos filtros son opcionales (null =
     * sin filtrar). Una píldora retirada sigue saliendo si la leyó.
     */
    List<UsuarioPildora> findParaColeccion(Usuario usuario, Integer categoriaId, FiltroColeccion filtro);

    /**
     * «Para leer»: las píldoras activas que están en cola y no ha leído, de la
     * que lleva más tiempo a la más nueva. Con la píldora y su ruta cargadas.
     */
    List<UsuarioPildora> findCola(int usuarioId);

    /** Todo el historial, incluidos los descartes: la exportación RGPD no filtra. */
    List<UsuarioPildora> findByUsuario(Usuario usuario);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);
}
