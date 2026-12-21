package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import java.util.List;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class ContenidoPildoraDAO implements IContenidoPildoraDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public List<PildoraTarjeta> findTarjetas(int pildoraId) {
        return em.createQuery(
                        "SELECT t FROM PildoraTarjeta t WHERE t.pildora.pildoraId = :id ORDER BY t.orden",
                        PildoraTarjeta.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<PildoraFuente> findFuentes(int pildoraId) {
        return em.createQuery(
                        "SELECT f FROM PildoraFuente f JOIN FETCH f.fuente " +
                        "WHERE f.pildora.pildoraId = :id ORDER BY f.orden",
                        PildoraFuente.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<PildoraAutor> findAutores(int pildoraId) {
        return em.createQuery(
                        "SELECT a FROM PildoraAutor a WHERE a.pildora.pildoraId = :id ORDER BY a.orden",
                        PildoraAutor.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }
}
