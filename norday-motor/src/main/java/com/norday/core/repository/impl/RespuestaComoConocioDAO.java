package com.norday.core.repository.impl;

import com.norday.core.model.RespuestaComoConocio;
import com.norday.core.repository.IRespuestaComoConocioDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RespuestaComoConocioDAO implements IRespuestaComoConocioDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void guardar(RespuestaComoConocio respuesta) {
        em.persist(respuesta);
    }
}
