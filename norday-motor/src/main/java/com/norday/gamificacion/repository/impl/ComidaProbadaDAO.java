package com.norday.gamificacion.repository.impl;

import com.norday.gamificacion.model.ComidaProbada;
import com.norday.gamificacion.repository.IComidaProbadaDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Repository
@Transactional
public class ComidaProbadaDAO implements IComidaProbadaDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void save(ComidaProbada comidaProbada) {
        em.persist(comidaProbada);
    }

    @Override
    public ComidaProbada find(int usuarioId, int productoId) {
        return em.find(ComidaProbada.class, new ComidaProbada.Clave(usuarioId, productoId));
    }

    @Override
    public List<ComidaProbada> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT c FROM ComidaProbada c WHERE c.usuarioId = :usuarioId ORDER BY c.primeraVez, c.productoId",
                        ComidaProbada.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM ComidaProbada c WHERE c.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }
}
