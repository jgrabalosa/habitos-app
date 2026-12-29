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
    @SuppressWarnings("unchecked")
    public List<Integer> findUsuariosConMedallasSinLogro() {
        return em.createNativeQuery("""
                        SELECT DISTINCT ut.usuario_id
                        FROM usuario_temario ut
                        JOIN logro l ON l.serie = 'CONO_SUBTEMA_' || ut.temario_id AND l.activo
                         AND CASE l.medalla WHEN 'BRONCE' THEN 1 WHEN 'PLATA' THEN 2 WHEN 'ORO' THEN 3 ELSE 4 END
                             <= ut.medallas
                        WHERE NOT EXISTS (SELECT 1 FROM usuario_logro ul
                                          WHERE ul.usuario_id = ut.usuario_id AND ul.logro_id = l.logro_id)
                        ORDER BY ut.usuario_id
                        """)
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
