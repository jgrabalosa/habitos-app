package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.AvisoConocimiento;
import com.norday.conocimiento.repository.IAvisoConocimientoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class AvisoConocimientoDAO implements IAvisoConocimientoDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public AvisoConocimiento findByUsuario(int usuarioId) {
        return em.find(AvisoConocimiento.class, usuarioId);
    }

    @Override
    public java.util.Map<Integer, AvisoConocimiento> findByUsuarios(java.util.Collection<Integer> ids) {
        java.util.Map<Integer, AvisoConocimiento> avisos = new java.util.HashMap<>();
        if (ids.isEmpty()) {
            return avisos;
        }
        for (AvisoConocimiento aviso : em.createQuery(
                        "SELECT a FROM AvisoConocimiento a WHERE a.usuarioId IN :ids", AvisoConocimiento.class)
                .setParameter("ids", ids)
                .getResultList()) {
            avisos.put(aviso.getUsuarioId(), aviso);
        }
        return avisos;
    }

    @Override
    public void save(AvisoConocimiento aviso) {
        em.persist(aviso);
    }

    @Override
    public void update(AvisoConocimiento aviso) {
        em.merge(aviso);
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM AvisoConocimiento a WHERE a.usuarioId = :usuarioId")
                .setParameter("usuarioId", usuarioId)
                .executeUpdate();
    }
}
