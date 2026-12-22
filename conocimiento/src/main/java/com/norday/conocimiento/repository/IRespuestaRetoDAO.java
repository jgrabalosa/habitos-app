package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.RespuestaReto;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface IRespuestaRetoDAO {

    void save(RespuestaReto respuesta);

    /** Las respuestas del usuario ese día (en su zona), en el orden en que se dieron. */
    List<RespuestaReto> findByUsuarioYDia(int usuarioId, LocalDate dia);

    /** Todo el historial, con su reto cargado: para la exportación RGPD. */
    List<RespuestaReto> findByUsuario(int usuarioId);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);

    /** La respuesta con esa clave, sea de quien sea; null si no hay. */
    RespuestaReto findByClave(UUID clave);

    /** Los ids de las píldoras cuyo reto inmediato ha contestado alguna vez, acertara o no. */
    Set<Integer> findPildorasConInmediatoContestado(int usuarioId);

    /** Los días con alguna respuesta, sin repetir, del más nuevo al más antiguo. */
    List<LocalDate> findDias(int usuarioId);

    /** Las píldoras cuya primera respuesta a un reto inmediato es de ese día (en su zona). */
    Set<Integer> findPildorasContestadasPorPrimeraVezEl(int usuarioId, LocalDate dia);

    /** Lo pagado por las respuestas de ese día: {monedas, xp}. */
    int[] premiadoDelDia(int usuarioId, LocalDate dia);

    /** Cuántas respuestas acertadas tiene, contando las repetidas del mismo reto. */
    long contarAciertos(int usuarioId);
}
