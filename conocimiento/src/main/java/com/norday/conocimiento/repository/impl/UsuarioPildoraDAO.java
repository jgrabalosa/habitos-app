package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Repository
@Transactional
public class UsuarioPildoraDAO implements IUsuarioPildoraDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public UsuarioPildora findByUsuarioYPildora(Usuario usuario, int pildoraId) {
        return em.createQuery(
                        "SELECT up FROM UsuarioPildora up " +
                        "WHERE up.usuario = :usuario AND up.pildora.pildoraId = :pildoraId",
                        UsuarioPildora.class)
                .setParameter("usuario", usuario)
                .setParameter("pildoraId", pildoraId)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public void save(UsuarioPildora usuarioPildora) {
        em.persist(usuarioPildora);
    }

    @Override
    public void update(UsuarioPildora usuarioPildora) {
        em.merge(usuarioPildora);
    }

    @Override
    public List<UsuarioPildora> findCola(int usuarioId) {
        return em.createQuery(
                        "SELECT up FROM UsuarioPildora up JOIN FETCH up.pildora p LEFT JOIN FETCH p.temario " +
                        "WHERE up.usuario.usuarioId = :usuarioId AND p.activa = true " +
                        "AND up.estado = com.norday.conocimiento.model.EstadoPildora.EN_COLA " +
                        "AND NOT EXISTS (SELECT 1 FROM LecturaPildora l " +
                        "                WHERE l.pildora = p AND l.usuario.usuarioId = :usuarioId) " +
                        "ORDER BY up.fechaUltimaInteraccion, up.id",
                        UsuarioPildora.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public List<UsuarioPildora> findByUsuario(Usuario usuario) {
        return em.createQuery(
                        "SELECT up FROM UsuarioPildora up WHERE up.usuario = :usuario ORDER BY up.id",
                        UsuarioPildora.class)
                .setParameter("usuario", usuario)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM UsuarioPildora up WHERE up.usuario.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }
}
