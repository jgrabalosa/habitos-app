package com.norday.core.repository.impl;

import com.norday.core.model.UsoApp;
import com.norday.core.repository.IUsoAppDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Repository
@Transactional
public class UsoAppDAO implements IUsoAppDAO {

    @PersistenceContext
    private EntityManager em;

    // Nativa con ON CONFLICT DO UPDATE: dos primeras peticiones del día casi a
    // la vez no chocan con la clave primaria. GREATEST evita que un día
    // anterior (otro servidor con el reloj atrasado) haga retroceder el último uso.
    @Override
    public void anotar(int usuarioId, String app, LocalDate hoy) {
        em.createNativeQuery(
                        "INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso) "
                                + "VALUES (:usuario, :app, :hoy, :hoy) "
                                + "ON CONFLICT (usuario_id, app) DO UPDATE "
                                + "SET ultimo_uso = GREATEST(usuario_app.ultimo_uso, EXCLUDED.ultimo_uso)")
                .setParameter("usuario", usuarioId)
                .setParameter("app", app)
                .setParameter("hoy", hoy)
                .executeUpdate();
    }

    @Override
    public List<UsoApp> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT u FROM UsoApp u WHERE u.usuarioId = :usuario "
                                + "ORDER BY u.primerUso, u.app", UsoApp.class)
                .setParameter("usuario", usuarioId)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM UsoApp u WHERE u.usuarioId = :usuario")
                .setParameter("usuario", usuarioId)
                .executeUpdate();
    }
}
