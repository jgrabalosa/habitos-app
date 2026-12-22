package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.repository.IContenidoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@Repository
@Transactional
public class ContenidoDAO implements IContenidoDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public List<Categoria> findRamas() {
        return em.createQuery("SELECT c FROM CategoriaConocimiento c ORDER BY c.categoriaId", Categoria.class)
                .getResultList();
    }

    @Override
    public List<Fuente> findFuentes() {
        return em.createQuery("SELECT f FROM Fuente f ORDER BY f.fuenteId", Fuente.class).getResultList();
    }

    @Override
    public List<Temario> findRutas() {
        return em.createQuery("SELECT t FROM Temario t JOIN FETCH t.categoria ORDER BY t.temarioId", Temario.class)
                .getResultList();
    }

    @Override
    public List<Pildora> findPildorasConCodigo() {
        return em.createQuery("SELECT p FROM Pildora p LEFT JOIN FETCH p.temario " +
                        "WHERE p.codigo IS NOT NULL ORDER BY p.pildoraId", Pildora.class)
                .getResultList();
    }

    @Override
    public List<Pildora> findPildorasActivasSinCodigo() {
        return em.createQuery("SELECT p FROM Pildora p LEFT JOIN FETCH p.temario " +
                        "WHERE p.codigo IS NULL AND p.activa = true ORDER BY p.pildoraId", Pildora.class)
                .getResultList();
    }

    @Override
    public List<PildoraTarjeta> findTarjetas(int pildoraId) {
        return em.createQuery("SELECT t FROM PildoraTarjeta t WHERE t.pildora.pildoraId = :id ORDER BY t.orden",
                        PildoraTarjeta.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<PildoraFuente> findFuentes(int pildoraId) {
        return em.createQuery("SELECT f FROM PildoraFuente f JOIN FETCH f.fuente " +
                        "WHERE f.pildora.pildoraId = :id ORDER BY f.orden", PildoraFuente.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<PildoraAutor> findAutores(int pildoraId) {
        return em.createQuery("SELECT a FROM PildoraAutor a WHERE a.pildora.pildoraId = :id ORDER BY a.orden",
                        PildoraAutor.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<PildoraCategoria> findCategorias(int pildoraId) {
        return em.createQuery("SELECT pc FROM PildoraCategoria pc JOIN FETCH pc.categoria " +
                        "WHERE pc.pildora.pildoraId = :id ORDER BY pc.id", PildoraCategoria.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<Reto> findRetos(int pildoraId) {
        return em.createQuery("SELECT r FROM Reto r WHERE r.pildora.pildoraId = :id ORDER BY r.retoId", Reto.class)
                .setParameter("id", pildoraId)
                .getResultList();
    }

    @Override
    public List<Reto> findRetosPorCodigo(Collection<String> codigos) {
        if (codigos.isEmpty()) {
            return List.of();
        }
        return em.createQuery("SELECT r FROM Reto r JOIN FETCH r.pildora WHERE r.codigo IN :codigos", Reto.class)
                .setParameter("codigos", codigos)
                .getResultList();
    }

    @Override
    public <T> T guardar(T nueva) {
        em.persist(nueva);
        return nueva;
    }

    @Override
    public void borrarHijo(Object hijo) {
        if (!(hijo instanceof PildoraTarjeta || hijo instanceof PildoraFuente || hijo instanceof PildoraAutor
                || hijo instanceof PildoraCategoria)) {
            throw new IllegalArgumentException("solo se borran tarjetas, fuentes, autores y categorías de una píldora");
        }
        em.remove(hijo);
    }

    @Override
    public void flush() {
        em.flush();
    }
}
