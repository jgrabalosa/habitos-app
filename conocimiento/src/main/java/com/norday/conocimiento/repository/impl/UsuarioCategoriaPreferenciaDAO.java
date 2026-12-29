package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.UsuarioCategoriaPreferencia;
import com.norday.conocimiento.repository.IUsuarioCategoriaPreferenciaDAO;
import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Repository
@Transactional
public class UsuarioCategoriaPreferenciaDAO implements IUsuarioCategoriaPreferenciaDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public List<UsuarioCategoriaPreferencia> findByUsuario(Usuario usuario) {
        return em.createQuery(
                        "SELECT p FROM UsuarioCategoriaPreferencia p " +
                        "WHERE p.usuario = :usuario ORDER BY p.categoria.orden",
                        UsuarioCategoriaPreferencia.class)
                .setParameter("usuario", usuario)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM UsuarioCategoriaPreferencia p WHERE p.usuario.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }
}
