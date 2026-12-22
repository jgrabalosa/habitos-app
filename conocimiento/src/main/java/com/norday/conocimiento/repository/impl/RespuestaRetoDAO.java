package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Repository
@Transactional
public class RespuestaRetoDAO implements IRespuestaRetoDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void save(RespuestaReto respuesta) {
        em.persist(respuesta);
    }

    @Override
    public List<RespuestaReto> findByUsuarioYDia(int usuarioId, LocalDate dia) {
        return em.createQuery(
                        "SELECT r FROM RespuestaReto r " +
                        "WHERE r.usuario.usuarioId = :usuarioId AND r.dia = :dia " +
                        "ORDER BY r.respondidaEn, r.id",
                        RespuestaReto.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dia", dia)
                .getResultList();
    }

    @Override
    public List<RespuestaReto> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT r FROM RespuestaReto r JOIN FETCH r.reto " +
                        "WHERE r.usuario.usuarioId = :usuarioId ORDER BY r.id",
                        RespuestaReto.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM RespuestaReto r WHERE r.usuario.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }

    @Override
    public RespuestaReto findByClave(UUID clave) {
        return em.createQuery("SELECT r FROM RespuestaReto r WHERE r.clave = :clave", RespuestaReto.class)
                .setParameter("clave", clave)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public Set<Integer> findPildorasConInmediatoContestado(int usuarioId) {
        return new LinkedHashSet<>(em.createQuery(
                        "SELECT DISTINCT r.reto.pildora.pildoraId FROM RespuestaReto r " +
                        "WHERE r.usuario.usuarioId = :usuarioId AND r.reto.inmediato = true",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList());
    }

    @Override
    public List<LocalDate> findDias(int usuarioId) {
        return em.createQuery(
                        "SELECT DISTINCT r.dia FROM RespuestaReto r " +
                        "WHERE r.usuario.usuarioId = :usuarioId ORDER BY r.dia DESC",
                        LocalDate.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public Set<Integer> findPildorasContestadasPorPrimeraVezEl(int usuarioId, LocalDate dia) {
        return new LinkedHashSet<>(em.createQuery(
                        "SELECT r.reto.pildora.pildoraId FROM RespuestaReto r " +
                        "WHERE r.usuario.usuarioId = :usuarioId AND r.reto.inmediato = true " +
                        "GROUP BY r.reto.pildora.pildoraId HAVING MIN(r.dia) = :dia",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dia", dia)
                .getResultList());
    }

    @Override
    public int[] premiadoDelDia(int usuarioId, LocalDate dia) {
        Object[] fila = em.createQuery(
                        "SELECT COALESCE(SUM(r.premioMonedas), 0), COALESCE(SUM(r.premioXp), 0) " +
                        "FROM RespuestaReto r WHERE r.usuario.usuarioId = :usuarioId AND r.dia = :dia",
                        Object[].class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dia", dia)
                .getSingleResult();
        return new int[]{((Number) fila[0]).intValue(), ((Number) fila[1]).intValue()};
    }

    /**
     * SQL nativo por las ventanas: el día de la respuesta anterior a ese reto y
     * si alguna de las anteriores fue un fallo. La última lectura de la píldora
     * solo se busca para los aciertos que ya pasan el corte de días.
     */
    @Override
    public ResumenRespuestas resumenParaLogros(int usuarioId, int dias) {
        Object[] fila = (Object[]) em.createNativeQuery("""
                        WITH ordenadas AS (
                            SELECT r.reto_id, r.acierto, r.dia, r.respondida_en, t.pildora_id, t.inmediato,
                                   LAG(r.dia) OVER orden AS dia_anterior,
                                   COUNT(*) FILTER (WHERE NOT r.acierto) OVER orden AS fallos
                            FROM respuesta_reto r JOIN reto t ON t.reto_id = r.reto_id
                            WHERE r.usuario_id = :usuarioId
                            WINDOW orden AS (PARTITION BY r.reto_id ORDER BY r.respondida_en, r.id)
                        ), miradas AS (
                            SELECT o.*, CASE
                                WHEN o.acierto AND NOT o.inmediato
                                     AND (o.dia_anterior IS NULL OR o.dia - o.dia_anterior >= :dias)
                                THEN COALESCE(o.dia - (
                                    SELECT MAX(l.dia) FROM lectura_pildora l
                                    WHERE l.usuario_id = :usuarioId AND l.pildora_id = o.pildora_id
                                      AND l.leida_en <= o.respondida_en) >= :dias, FALSE)
                                ELSE FALSE END AS recordado
                            FROM ordenadas o
                        )
                        SELECT COUNT(*) FILTER (WHERE acierto),
                               COUNT(*) FILTER (WHERE acierto AND NOT inmediato),
                               COUNT(*) FILTER (WHERE acierto AND fallos > 0),
                               COUNT(DISTINCT reto_id) FILTER (WHERE recordado),
                               COUNT(*) FILTER (WHERE recordado AND dia_anterior IS NULL)
                        FROM miradas
                        """)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dias", dias)
                .getSingleResult();
        return new ResumenRespuestas(numero(fila[0]), numero(fila[1]), numero(fila[2]), numero(fila[3]),
                numero(fila[4]));
    }

    private static long numero(Object valor) {
        return ((Number) valor).longValue();
    }
}
