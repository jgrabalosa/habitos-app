package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.repository.IUsuarioTemarioDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
@Transactional
public class UsuarioTemarioDAO implements IUsuarioTemarioDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public List<UsuarioTemario> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT ut FROM UsuarioTemario ut JOIN FETCH ut.temario " +
                        "WHERE ut.usuario.usuarioId = :usuarioId ORDER BY ut.id",
                        UsuarioTemario.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public void save(UsuarioTemario usuarioTemario) {
        em.persist(usuarioTemario);
    }

    @Override
    public void update(UsuarioTemario usuarioTemario) {
        em.merge(usuarioTemario);
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM UsuarioTemario ut WHERE ut.usuario.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }
}
