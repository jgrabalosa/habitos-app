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
     * Tampoco un reto inmediato, contestado o no: va pegado a su píldora («te
     * falta el reto»), se contesta una vez y no vuelve.
     */
    List<UsuarioReto> findVencidos(int usuarioId, LocalDateTime ahora, int limite);

    /** Cuántos retos vencidos tiene el usuario, con el mismo criterio que {@link #findVencidos}. */
    long contarVencidos(int usuarioId, LocalDateTime ahora);

    /**
     * Los usuarios distintos con al menos un reto en la bandeja (el interruptor
     * del aviso de Conocimiento se mira aparte, no aquí), con la misma regla que {@link #contarVencidos}.
     */
    List<com.norday.core.model.Usuario> findUsuariosConRetosEnBandeja(LocalDateTime ahoraUtc);

    /**
     * Los atrasados, los que miran el freno: de los de la bandeja, los que
     * vencieron antes de que empezara hoy para el usuario (en UTC).
     */
    long contarAtrasados(int usuarioId, LocalDateTime inicioDeHoy);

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
