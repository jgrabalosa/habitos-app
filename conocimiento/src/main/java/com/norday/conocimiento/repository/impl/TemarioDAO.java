package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.Temario;
import java.util.List;
import com.norday.conocimiento.repository.ITemarioDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class TemarioDAO implements ITemarioDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Temario findById(int id) {
        return em.createQuery("SELECT t FROM Temario t JOIN FETCH t.categoria WHERE t.temarioId = :id",
                        Temario.class)
                .setParameter("id", id)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public List<Temario> findActivos(Integer ramaId) {
        return em.createQuery(
                        "SELECT t FROM Temario t JOIN FETCH t.categoria c WHERE t.activo = true " +
                        "ORDER BY c.orden, c.categoriaId, t.orden, t.temarioId",
                        Temario.class)
                .getResultStream()
                .filter(t -> ramaId == null || t.getCategoria().getCategoriaId() == ramaId)
                .toList();
    }
}
