package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.UsuarioReto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public interface IUsuarioRetoDAO {

    void save(UsuarioReto usuarioReto);

    /**
     * La bandeja: los retos del usuario que ya han vencido ({@code venceEn}
     * anterior o igual a {@code ahora}, en UTC), del más antiguo al más nuevo,
     * como mucho {@code limite}. Con el reto cargado. Los retos retirados
     * ({@code activo = false}) y los de una píldora retirada no salen.
     *
     * Tampoco un reto inmediato que no se ha contestado nunca
     * ({@code repasos = 0}): ese se queda pegado a su píldora («te falta el
     * reto») y no cuenta para el freno. Una vez contestado, vuelve aquí cuando
     * le toca, como los demás.
     */
    List<UsuarioReto> findVencidos(int usuarioId, LocalDateTime ahora, int limite);

    /** Cuántos retos vencidos tiene el usuario, con el mismo criterio que {@link #findVencidos}. */
    long contarVencidos(int usuarioId, LocalDateTime ahora);

    /** Todos los repasos del usuario, con su reto cargado: para la exportación RGPD. */
    List<UsuarioReto> findByUsuario(int usuarioId);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);

    /** El repaso de ese reto para ese usuario, con el reto y su píldora cargados; null si no lo tiene. */
    UsuarioReto findByUsuarioYReto(int usuarioId, int retoId);

    /** Los ids de los retos de esa píldora que el usuario ya tiene programados. */
    Set<Integer> findRetosProgramados(int usuarioId, int pildoraId);

    /** Cuántos de los retos programados de esa píldora no son el inmediato. */
    long contarNoInmediatos(int usuarioId, int pildoraId);
}
