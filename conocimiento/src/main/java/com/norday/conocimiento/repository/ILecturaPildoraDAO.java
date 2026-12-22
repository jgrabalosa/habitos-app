package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.LecturaPildora;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface ILecturaPildoraDAO {

    void save(LecturaPildora lectura);

    /** Las lecturas del usuario ese día (en su zona), en el orden en que se hicieron. */
    List<LecturaPildora> findByUsuarioYDia(int usuarioId, LocalDate dia);

    /** Todo el historial, con su píldora cargada: para la exportación RGPD. */
    List<LecturaPildora> findByUsuario(int usuarioId);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);

    /** La lectura con esa clave, sea de quien sea; null si no hay. */
    LecturaPildora findByClave(UUID clave);

    /** La primera lectura de esa píldora que guardó el usuario; null si no la ha leído. */
    LecturaPildora findPrimeraDe(int usuarioId, int pildoraId);

    /** Los ids de las píldoras que el usuario ha leído alguna vez. */
    Set<Integer> findPildorasLeidas(int usuarioId);

    /** Por píldora leída, el último día (del usuario) en que la leyó. */
    Map<Integer, LocalDate> findUltimoDiaPorPildora(int usuarioId);

    /** Los días con alguna lectura, sin repetir, del más nuevo al más antiguo. */
    List<LocalDate> findDias(int usuarioId);

    /** Si ha leído ese día alguna píldora por primera vez. Releer no cuenta. */
    boolean haEstrenadoPildoraEl(int usuarioId, LocalDate dia);

    /** Si ha leído alguna píldora en dos días distintos o más. */
    boolean haReleidoOtroDia(int usuarioId);

    /**
     * Los usuarios con los avisos de la app encendidos y alguna lectura o
     * respuesta de ese día o posterior. Solo la criba de quien puede tener racha.
     */
    List<com.norday.core.model.Usuario> findUsuariosConActividadDesde(LocalDate dia);

    /** Lo pagado por las lecturas de ese día: {monedas, xp}. */
    int[] premiadoDelDia(int usuarioId, LocalDate dia);

    /**
     * «Te falta el reto»: las píldoras activas que ha leído, con un reto
     * inmediato activo y sin haber contestado ninguno de los suyos. La leída
     * hace más tiempo, primero.
     */
    List<Integer> findPildorasConRetoPendiente(int usuarioId);

    /**
     * Los ids de las rutas activas en las que ha leído alguna píldora activa:
     * la de la lectura más reciente, primero.
     */
    List<Integer> findRutasPorUltimaLectura(int usuarioId);
}
