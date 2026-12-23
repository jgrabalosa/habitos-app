package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class ContenidoPildoraDAO implements IContenidoPildoraDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public List<PildoraTarjeta> findTarjetas(int pildoraId) {
        return em.createQuery(
                        "SELECT t FROM PildoraTarjeta t WHERE t.pildora.pildoraId = :id ORDER BY t.orden",
                        PildoraTarjeta.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public String findPortadaSvg(int pildoraId) {
        return em.createQuery(
                        "SELECT t.visualSvg FROM PildoraTarjeta t WHERE t.pildora.pildoraId = :id " +
                        "AND t.tipo = com.norday.conocimiento.model.TipoTarjeta.NORI_APERTURA " +
                        "AND t.visualSvg IS NOT NULL ORDER BY t.orden",
                        String.class)
                .setParameter("id", pildoraId)
                .setMaxResults(1)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public Map<Integer, String> findPortadasDeRutas(Collection<Integer> temarioIds) {
        if (temarioIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> filas = em.createQuery(
                        "SELECT p.temario.temarioId, t.visualSvg FROM PildoraTarjeta t JOIN t.pildora p " +
                        "WHERE p.temario.temarioId IN :ids AND p.activa = true " +
                        "AND t.tipo = com.norday.conocimiento.model.TipoTarjeta.NORI_APERTURA " +
                        "AND t.visualSvg IS NOT NULL " +
                        "ORDER BY p.nivel, p.ordenTemario, p.pildoraId, t.orden",
                        Object[].class)
                .setParameter("ids", temarioIds)
                .getResultList();
        Map<Integer, String> portadas = new HashMap<>();
        for (Object[] fila : filas) {
            portadas.putIfAbsent((Integer) fila[0], (String) fila[1]);
        }
        return portadas;
    }

    @Override
    public Map<Integer, String> findPortadas(Collection<Integer> pildoraIds) {
        if (pildoraIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> filas = em.createQuery(
                        "SELECT t.pildora.pildoraId, t.visualSvg FROM PildoraTarjeta t " +
                        "WHERE t.pildora.pildoraId IN :ids " +
                        "AND t.tipo = com.norday.conocimiento.model.TipoTarjeta.NORI_APERTURA " +
                        "AND t.visualSvg IS NOT NULL ORDER BY t.orden",
                        Object[].class)
                .setParameter("ids", pildoraIds)
                .getResultList();
        Map<Integer, String> portadas = new HashMap<>();
        for (Object[] fila : filas) {
            portadas.putIfAbsent((Integer) fila[0], (String) fila[1]);
        }
        return portadas;
    }

    @Override
    public Map<Integer, Fuente> findPrimerasFuentes(Collection<Integer> pildoraIds) {
        if (pildoraIds.isEmpty()) {
            return Map.of();
        }
        List<PildoraFuente> filas = em.createQuery(
                        "SELECT f FROM PildoraFuente f JOIN FETCH f.fuente " +
                        "WHERE f.pildora.pildoraId IN :ids ORDER BY f.orden",
                        PildoraFuente.class)
                .setParameter("ids", pildoraIds)
                .getResultList();
        Map<Integer, Fuente> fuentes = new HashMap<>();
        for (PildoraFuente fila : filas) {
            fuentes.putIfAbsent(fila.getPildora().getPildoraId(), fila.getFuente());
        }
        return fuentes;
    }

    @Override
    public List<PildoraFuente> findFuentes(int pildoraId) {
        return em.createQuery(
                        "SELECT f FROM PildoraFuente f JOIN FETCH f.fuente " +
                        "WHERE f.pildora.pildoraId = :id ORDER BY f.orden",
                        PildoraFuente.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<PildoraAutor> findAutores(int pildoraId) {
        return em.createQuery(
                        "SELECT a FROM PildoraAutor a WHERE a.pildora.pildoraId = :id ORDER BY a.orden",
                        PildoraAutor.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }
}
