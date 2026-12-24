package com.norday.core.repository.impl;

import com.norday.core.model.CodigoRecuperacion;
import com.norday.core.repository.ICodigoRecuperacionDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;

@Repository
@Transactional
public class CodigoRecuperacionDAO implements ICodigoRecuperacionDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void save(CodigoRecuperacion codigo) {
        em.persist(codigo);
    }

    @Override
    public CodigoRecuperacion findVigenteByEmail(String email) {
        return em.createQuery(
                        "SELECT c FROM CodigoRecuperacion c " +
                                "WHERE c.email = :email " +
                                "AND c.usado = false AND c.fechaExpiracion > :ahora " +
                                "ORDER BY c.fechaExpiracion DESC", CodigoRecuperacion.class)
                .setParameter("email", email)
                .setParameter("ahora", LocalDateTime.now())
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    @Override
    public boolean gastarIntento(int codigoId, int maximo) {
        return em.createNativeQuery("UPDATE codigo_recuperacion SET intentos = intentos + 1 "
                        + "WHERE codigo_id = :id AND usado = false AND intentos < :maximo")
                .setParameter("id", codigoId)
                .setParameter("maximo", maximo)
                .executeUpdate() == 1;
    }

    @Override
    public long contarQueCaducanDespuesDe(String email, LocalDateTime cuando) {
        return em.createQuery("SELECT COUNT(c) FROM CodigoRecuperacion c "
                        + "WHERE c.email = :email AND c.fechaExpiracion > :cuando", Long.class)
                .setParameter("email", email)
                .setParameter("cuando", cuando)
                .getSingleResult();
    }

    @Override
    public void update(CodigoRecuperacion codigo) {
        em.merge(codigo);
    }

    @Override
    public void invalidarCodigosDeEmail(String email) {
        em.createQuery(
                        "UPDATE CodigoRecuperacion c SET c.usado = true " +
                                "WHERE c.email = :email AND c.usado = false")
                .setParameter("email", email)
                .executeUpdate();
    }

    @Override
    public void deleteByEmail(String email) {
        // Todas las filas del email, usadas o no: al eliminar la cuenta no
        // debe quedar ningún rastro del email en esta tabla.
        em.createQuery(
                        "DELETE FROM CodigoRecuperacion c WHERE c.email = :email")
                .setParameter("email", email)
                .executeUpdate();
    }
}