package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Repository
@Transactional
public class UsuarioRetoDAO implements IUsuarioRetoDAO {

    /**
     * Los retos que van a la bandeja, en un solo sitio para que la lista y los
     * recuentos no digan cosas distintas. {@code r} es el reto. Nunca el
     * inmediato: ese va pegado a su píldora.
     */
    static final String DE_LA_BANDEJA =
            "r.activo = true AND r.pildora.activa = true AND r.inmediato = false ";

    private static final String EN_LA_BANDEJA =
            "WHERE ur.usuario.usuarioId = :usuarioId AND ur.venceEn <= :ahora AND " + DE_LA_BANDEJA;

    @PersistenceContext
    private EntityManager em;

    @Override
    public void save(UsuarioReto usuarioReto) {
        em.persist(usuarioReto);
    }

    /** El id desempata: dos retos que vencen en el mismo instante salen siempre en el mismo orden. */
    @Override
    public List<UsuarioReto> findVencidos(int usuarioId, LocalDateTime ahora, int limite) {
        return em.createQuery(
                        "SELECT ur FROM UsuarioReto ur JOIN FETCH ur.reto r " +
                        EN_LA_BANDEJA +
                        "ORDER BY ur.venceEn, ur.id",
                        UsuarioReto.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("ahora", ahora)
                .setMaxResults(limite)
                .getResultList();
    }

    @Override
    public long contarVencidos(int usuarioId, LocalDateTime ahora) {
        return em.createQuery(
                        "SELECT COUNT(ur) FROM UsuarioReto ur JOIN ur.reto r " + EN_LA_BANDEJA,
                        Long.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("ahora", ahora)
                .getSingleResult();
    }

    @Override
    public List<com.norday.core.model.Usuario> findUsuariosConRetosEnBandeja(LocalDateTime ahoraUtc) {
        return em.createQuery(
                        "SELECT u FROM Usuario u WHERE u.avisosApp = true AND EXISTS (" +
                        "SELECT 1 FROM UsuarioReto ur JOIN ur.reto r " +
                        "WHERE ur.usuario = u AND ur.venceEn <= :ahora AND " + DE_LA_BANDEJA + ")",
                        com.norday.core.model.Usuario.class)
                .setParameter("ahora", ahoraUtc)
                .getResultList();
    }

    @Override
    public long contarAtrasados(int usuarioId, LocalDateTime inicioDeHoy) {
        return em.createQuery(
                        "SELECT COUNT(ur) FROM UsuarioReto ur JOIN ur.reto r " +
                        "WHERE ur.usuario.usuarioId = :usuarioId AND ur.venceEn < :inicioDeHoy AND " + DE_LA_BANDEJA,
                        Long.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("inicioDeHoy", inicioDeHoy)
                .getSingleResult();
    }

    @Override
    public List<UsuarioReto> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT ur FROM UsuarioReto ur JOIN FETCH ur.reto " +
                        "WHERE ur.usuario.usuarioId = :usuarioId ORDER BY ur.id",
                        UsuarioReto.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM UsuarioReto ur WHERE ur.usuario.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }

    @Override
    public UsuarioReto findByUsuarioYReto(int usuarioId, int retoId) {
        return em.createQuery(
                        "SELECT ur FROM UsuarioReto ur JOIN FETCH ur.reto r JOIN FETCH r.pildora " +
                        "WHERE ur.usuario.usuarioId = :usuarioId AND r.retoId = :retoId",
                        UsuarioReto.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("retoId", retoId)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public Set<Integer> findRetosProgramados(int usuarioId, int pildoraId) {
        return new LinkedHashSet<>(em.createQuery(
                        "SELECT ur.reto.retoId FROM UsuarioReto ur " +
                        "WHERE ur.usuario.usuarioId = :usuarioId AND ur.reto.pildora.pildoraId = :pildoraId",
                        Integer.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("pildoraId", pildoraId)
                .getResultList());
    }

    @Override
    public long contarNoInmediatos(int usuarioId, int pildoraId) {
        return em.createQuery(
                        "SELECT COUNT(ur) FROM UsuarioReto ur " +
                        "WHERE ur.usuario.usuarioId = :usuarioId AND ur.reto.pildora.pildoraId = :pildoraId " +
                        "AND ur.reto.inmediato = false",
                        Long.class)
                .setParameter("usuarioId", usuarioId)
                .setParameter("pildoraId", pildoraId)
                .getSingleResult();
    }
}
