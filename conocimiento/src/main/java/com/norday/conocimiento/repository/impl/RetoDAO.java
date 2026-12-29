package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.Reto;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.norday.conocimiento.repository.IRetoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RetoDAO implements IRetoDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Reto findById(int id) {
        return em.createQuery("SELECT r FROM Reto r JOIN FETCH r.pildora WHERE r.retoId = :id", Reto.class)
                .setParameter("id", id)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public List<Reto> findActivosDePildora(int pildoraId) {
        return em.createQuery(
                        "SELECT r FROM Reto r WHERE r.pildora.pildoraId = :pildoraId AND r.activo = true " +
                        "ORDER BY r.retoId",
                        Reto.class)
                .setParameter("pildoraId", pildoraId)
                .getResultList();
    }

    @Override
    public Reto findInmediatoActivo(int pildoraId) {
        return findActivosDePildora(pildoraId).stream().filter(Reto::isInmediato).findFirst().orElse(null);
    }

    @Override
    public Set<Integer> findPildorasConInmediatoActivo() {
        return new LinkedHashSet<>(em.createQuery(
                        "SELECT DISTINCT r.pildora.pildoraId FROM Reto r " +
                        "WHERE r.inmediato = true AND r.activo = true",
                        Integer.class)
                .getResultList());
    }
}
