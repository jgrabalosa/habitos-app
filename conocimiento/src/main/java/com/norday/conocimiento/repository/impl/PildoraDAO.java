package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.repository.IPildoraDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.Collection;
import java.util.List;

@Repository
@Transactional
public class PildoraDAO implements IPildoraDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Pildora findById(int id) {
        return em.find(Pildora.class, id);
    }

    @Override
    public List<Pildora> findActivasConRuta() {
        return em.createQuery(
                        "SELECT p FROM Pildora p JOIN FETCH p.temario t " +
                        "WHERE p.activa = true AND t.activo = true " +
                        "ORDER BY t.orden, t.temarioId, p.nivel, p.ordenTemario, p.pildoraId",
                        Pildora.class)
                .getResultList();
    }

    @Override
    public List<Pildora> findLeidasRetiradas(int usuarioId) {
        return em.createQuery(
                        "SELECT p FROM Pildora p JOIN FETCH p.temario t JOIN FETCH t.categoria c " +
                        "WHERE (p.activa = false OR t.activo = false) " +
                        "AND EXISTS (SELECT 1 FROM LecturaPildora l " +
                        "            WHERE l.pildora = p AND l.usuario.usuarioId = :usuarioId) " +
                        "ORDER BY c.orden, c.categoriaId, t.orden, t.temarioId, p.nivel, p.ordenTemario, p.pildoraId",
                        Pildora.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public List<PildoraCategoria> findPrincipales(Collection<Integer> pildoraIds) {
        if (pildoraIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(
                        "SELECT pc FROM PildoraCategoria pc JOIN FETCH pc.categoria " +
                        "WHERE pc.pildora.pildoraId IN :ids AND pc.esPrincipal = true",
                        PildoraCategoria.class)
                .setParameter("ids", pildoraIds)
                .getResultList();
    }

}
