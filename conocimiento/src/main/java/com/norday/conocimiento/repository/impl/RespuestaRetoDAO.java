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

    @Override
    public long contarAciertos(int usuarioId) {
        return em.createQuery(
                        "SELECT COUNT(r) FROM RespuestaReto r " +
                        "WHERE r.usuario.usuarioId = :usuarioId AND r.acierto = true",
                        Long.class)
                .setParameter("usuarioId", usuarioId)
                .getSingleResult();
    }
}
