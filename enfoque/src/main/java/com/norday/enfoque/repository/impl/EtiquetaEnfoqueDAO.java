package com.norday.enfoque.repository.impl;

import com.norday.enfoque.model.EtiquetaEnfoque;
import com.norday.enfoque.repository.IEtiquetaEnfoqueDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class EtiquetaEnfoqueDAO implements IEtiquetaEnfoqueDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public EtiquetaEnfoque findDelUsuario(int usuarioId, int id) {
        return em.createQuery(
                        "SELECT e FROM EtiquetaEnfoque e WHERE e.id = :id AND e.usuario.usuarioId = :usuario",
                        EtiquetaEnfoque.class)
                .setParameter("id", id)
                .setParameter("usuario", usuarioId)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    @Override
    public List<EtiquetaEnfoque> activas(int usuarioId) {
        return em.createQuery(
                        "SELECT e FROM EtiquetaEnfoque e WHERE e.usuario.usuarioId = :usuario"
                                + " AND e.archivada = false ORDER BY e.orden, e.id", EtiquetaEnfoque.class)
                .setParameter("usuario", usuarioId)
                .getResultList();
    }

    @Override
    public List<EtiquetaEnfoque> todas(int usuarioId) {
        return em.createQuery(
                        "SELECT e FROM EtiquetaEnfoque e WHERE e.usuario.usuarioId = :usuario ORDER BY e.id",
                        EtiquetaEnfoque.class)
                .setParameter("usuario", usuarioId)
                .getResultList();
    }

    @Override
    public int contarActivas(int usuarioId) {
        return em.createQuery(
                        "SELECT COUNT(e) FROM EtiquetaEnfoque e WHERE e.usuario.usuarioId = :usuario"
                                + " AND e.archivada = false", Long.class)
                .setParameter("usuario", usuarioId)
                .getSingleResult().intValue();
    }

    @Override
    public boolean existeNombre(int usuarioId, String nombre, int excepto) {
        return !em.createQuery(
                        "SELECT e.id FROM EtiquetaEnfoque e WHERE e.usuario.usuarioId = :usuario"
                                + " AND e.archivada = false AND LOWER(e.nombre) = LOWER(:nombre) AND e.id <> :excepto",
                        Integer.class)
                .setParameter("usuario", usuarioId)
                .setParameter("nombre", nombre)
                .setParameter("excepto", excepto)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }

    @Override
    public int ordenMaximo(int usuarioId) {
        Integer maximo = em.createQuery(
                        "SELECT MAX(e.orden) FROM EtiquetaEnfoque e WHERE e.usuario.usuarioId = :usuario"
                                + " AND e.archivada = false", Integer.class)
                .setParameter("usuario", usuarioId)
                .getSingleResult();
        return maximo == null ? -1 : maximo;
    }

    @Override
    public EtiquetaEnfoque guardar(EtiquetaEnfoque etiqueta) {
        if (etiqueta.getId() == 0) {
            em.persist(etiqueta);
            em.flush();
            return etiqueta;
        }
        EtiquetaEnfoque guardada = em.merge(etiqueta);
        em.flush();
        return guardada;
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM EtiquetaEnfoque e WHERE e.usuario.usuarioId = :usuario")
                .setParameter("usuario", usuarioId)
                .executeUpdate();
    }
}
