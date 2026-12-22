package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
@Transactional
public class LecturaPildoraDAO implements ILecturaPildoraDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void save(LecturaPildora lectura) {
        em.persist(lectura);
    }

    @Override
    public List<LecturaPildora> findByUsuarioYDia(int usuarioId, LocalDate dia) {
        return em.createQuery(
                        "SELECT l FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId AND l.dia = :dia " +
                        "ORDER BY l.leidaEn, l.id",
                        LecturaPildora.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dia", dia)
                .getResultList();
    }

    @Override
    public List<LecturaPildora> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT l FROM LecturaPildora l JOIN FETCH l.pildora " +
                        "WHERE l.usuario.usuarioId = :usuarioId ORDER BY l.id",
                        LecturaPildora.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM LecturaPildora l WHERE l.usuario.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }

    @Override
    public LecturaPildora findByClave(UUID clave) {
        return em.createQuery("SELECT l FROM LecturaPildora l WHERE l.clave = :clave", LecturaPildora.class)
                .setParameter("clave", clave)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public LecturaPildora findPrimeraDe(int usuarioId, int pildoraId) {
        return em.createQuery(
                        "SELECT l FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId AND l.pildora.pildoraId = :pildoraId " +
                        "ORDER BY l.id",
                        LecturaPildora.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("pildoraId", pildoraId)
                .setMaxResults(1)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public Set<Integer> findPildorasLeidas(int usuarioId) {
        return new LinkedHashSet<>(em.createQuery(
                        "SELECT DISTINCT l.pildora.pildoraId FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList());
    }

    @Override
    public Map<Integer, LocalDate> findUltimoDiaPorPildora(int usuarioId) {
        Map<Integer, LocalDate> dias = new LinkedHashMap<>();
        for (Object[] fila : em.createQuery(
                        "SELECT l.pildora.pildoraId, MAX(l.dia) FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId GROUP BY l.pildora.pildoraId",
                        Object[].class)
                .setParameter("usuarioId", usuarioId)
                .getResultList()) {
            dias.put((Integer) fila[0], (LocalDate) fila[1]);
        }
        return dias;
    }

    @Override
    public List<LocalDate> findDias(int usuarioId) {
        return em.createQuery(
                        "SELECT DISTINCT l.dia FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId ORDER BY l.dia DESC",
                        LocalDate.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public boolean haEstrenadoPildoraEl(int usuarioId, LocalDate dia) {
        return !em.createQuery(
                        "SELECT l.pildora.pildoraId FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId " +
                        "GROUP BY l.pildora.pildoraId HAVING MIN(l.dia) = :dia",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dia", dia)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }

    @Override
    public boolean haReleidoOtroDia(int usuarioId) {
        return !em.createQuery(
                        "SELECT l.pildora.pildoraId FROM LecturaPildora l " +
                        "WHERE l.usuario.usuarioId = :usuarioId " +
                        "GROUP BY l.pildora.pildoraId HAVING COUNT(DISTINCT l.dia) > 1",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }

    @Override
    public List<com.norday.core.model.Usuario> findUsuariosConActividadDesde(LocalDate dia) {
        return em.createQuery(
                        "SELECT u FROM Usuario u WHERE u.avisosApp = true AND (" +
                        "EXISTS (SELECT 1 FROM LecturaPildora l WHERE l.usuario = u AND l.dia >= :dia) OR " +
                        "EXISTS (SELECT 1 FROM RespuestaReto rr WHERE rr.usuario = u AND rr.dia >= :dia))",
                        com.norday.core.model.Usuario.class)
                .setParameter("dia", dia)
                .getResultList();
    }

    @Override
    public int[] premiadoDelDia(int usuarioId, LocalDate dia) {
        Object[] fila = em.createQuery(
                        "SELECT COALESCE(SUM(l.premioMonedas), 0), COALESCE(SUM(l.premioXp), 0) " +
                        "FROM LecturaPildora l WHERE l.usuario.usuarioId = :usuarioId AND l.dia = :dia",
                        Object[].class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("dia", dia)
                .getSingleResult();
        return new int[]{((Number) fila[0]).intValue(), ((Number) fila[1]).intValue()};
    }

    @Override
    public List<Integer> findPildorasConRetoPendiente(int usuarioId) {
        return em.createQuery(
                        "SELECT p.pildoraId FROM LecturaPildora l JOIN l.pildora p " +
                        "WHERE l.usuario.usuarioId = :usuarioId AND p.activa = true " +
                        "AND EXISTS (SELECT 1 FROM Reto r " +
                        "            WHERE r.pildora = p AND r.inmediato = true AND r.activo = true) " +
                        "AND NOT EXISTS (SELECT 1 FROM RespuestaReto rr " +
                        "                WHERE rr.usuario.usuarioId = :usuarioId " +
                        "                AND rr.reto.pildora = p AND rr.reto.inmediato = true) " +
                        "GROUP BY p.pildoraId ORDER BY MIN(l.leidaEn), p.pildoraId",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public List<Integer> findRutasPorUltimaLectura(int usuarioId) {
        return em.createQuery(
                        "SELECT t.temarioId FROM LecturaPildora l JOIN l.pildora p JOIN p.temario t " +
                        "WHERE l.usuario.usuarioId = :usuarioId AND p.activa = true AND t.activo = true " +
                        "GROUP BY t.temarioId ORDER BY MAX(l.leidaEn) DESC, MAX(l.id) DESC",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }
}
