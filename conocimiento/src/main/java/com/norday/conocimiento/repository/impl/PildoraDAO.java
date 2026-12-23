package com.norday.conocimiento.repository.impl;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.Collection;
import java.util.List;

@Repository
@Transactional
public class PildoraDAO implements IPildoraDAO {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Pildora findById(int id) {
        return em.find(Pildora.class, id);
    }

    /**
     * Fuera lo que tiene cualquier estado que no sea DESCARTADA, y lo leído
     * aunque el estado no lo diga (ver EstadoPildora). Lo descartado
     * sigue en el resultado: filtrarlo aquí obligaría a meter en SQL el conteo
     * de interacciones posteriores, y esa regla se lee mucho mejor en Java.
     */
    @Override
    public List<Pildora> findActivasElegibles(Usuario usuario, int categoriaId) {
        return em.createQuery(
                        "SELECT p FROM Pildora p " +
                        "WHERE p.activa = true " +
                        "AND EXISTS (SELECT 1 FROM PildoraCategoria pc " +
                        "            WHERE pc.pildora = p AND pc.categoria.categoriaId = :categoriaId) " +
                        "AND NOT EXISTS (SELECT 1 FROM UsuarioPildora up " +
                        "                WHERE up.pildora = p AND up.usuario = :usuario " +
                        "                AND up.estado <> com.norday.conocimiento.model.EstadoPildora.DESCARTADA) " +
                        "AND NOT EXISTS (SELECT 1 FROM LecturaPildora l " +
                        "                WHERE l.pildora = p AND l.usuario = :usuario)",
                        Pildora.class)
                .setParameter("categoriaId", categoriaId)
                .setParameter("usuario", usuario)
                .getResultList();
    }

    @Override
    public PildoraCategoria findCategoriaPrincipal(int pildoraId) {
        return em.createQuery(
                        "SELECT pc FROM PildoraCategoria pc " +
                        "WHERE pc.pildora.pildoraId = :pildoraId AND pc.esPrincipal = true",
                        PildoraCategoria.class)
                .setParameter("pildoraId", pildoraId)
                .getResultStream().findFirst().orElse(null);
    }

    @Override
    public List<Categoria> findCategorias(int pildoraId) {
        return em.createQuery(
                        "SELECT pc.categoria FROM PildoraCategoria pc " +
                        "WHERE pc.pildora.pildoraId = :pildoraId " +
                        "ORDER BY pc.esPrincipal DESC, pc.categoria.orden",
                        Categoria.class)
                .setParameter("pildoraId", pildoraId)
                .getResultList();
    }

    @Override
    public List<Pildora> findActivasDeRuta(int temarioId) {
        return em.createQuery(
                        "SELECT p FROM Pildora p JOIN FETCH p.temario t " +
                        "WHERE t.temarioId = :temarioId AND p.activa = true " +
                        "ORDER BY p.nivel, p.ordenTemario, p.pildoraId",
                        Pildora.class)
                .setParameter("temarioId", temarioId)
                .getResultList();
    }

    @Override
    public List<Pildora> findActivasConRuta() {
        return em.createQuery(
                        "SELECT p FROM Pildora p JOIN FETCH p.temario t " +
                        "WHERE p.activa = true AND t.activo = true " +
                        "ORDER BY t.orden, t.temarioId, p.nivel, p.ordenTemario, p.pildoraId",
                        Pildora.class)
                .getResultList();
    }

    @Override
    public List<Pildora> findLeidasRetiradas(int usuarioId) {
        return em.createQuery(
                        "SELECT p FROM Pildora p JOIN FETCH p.temario t JOIN FETCH t.categoria c " +
                        "WHERE (p.activa = false OR t.activo = false) " +
                        "AND EXISTS (SELECT 1 FROM LecturaPildora l " +
                        "            WHERE l.pildora = p AND l.usuario.usuarioId = :usuarioId) " +
                        "ORDER BY c.orden, c.categoriaId, t.orden, t.temarioId, p.nivel, p.ordenTemario, p.pildoraId",
                        Pildora.class)
                .setParameter("usuarioId", usuarioId)
                .getResultList();
    }

    @Override
    public List<PildoraCategoria> findPrincipales(Collection<Integer> pildoraIds) {
        if (pildoraIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(
                        "SELECT pc FROM PildoraCategoria pc JOIN FETCH pc.categoria " +
                        "WHERE pc.pildora.pildoraId IN :ids AND pc.esPrincipal = true",
                        PildoraCategoria.class)
                .setParameter("ids", pildoraIds)
                .getResultList();
    }

    @Override
    public List<Pildora> findNuevasDeNivelUno(int usuarioId, int limite) {
        return em.createQuery(
                        "SELECT p FROM PildoraCategoria pc JOIN pc.pildora p JOIN pc.categoria c " +
                        "LEFT JOIN p.temario t " +
                        "WHERE pc.esPrincipal = true AND p.activa = true AND p.nivel = 1 " +
                        "AND EXISTS (SELECT 1 FROM UsuarioCategoriaPreferencia pref " +
                        "            WHERE pref.usuario.usuarioId = :usuarioId AND pref.categoria = c " +
                        "            AND pref.estado = com.norday.conocimiento.model.EstadoPreferenciaCategoria.QUIERE) " +
                        "AND NOT EXISTS (SELECT 1 FROM LecturaPildora l " +
                        "                WHERE l.pildora = p AND l.usuario.usuarioId = :usuarioId) " +
                        "AND NOT EXISTS (SELECT 1 FROM UsuarioPildora up " +
                        "                WHERE up.pildora = p AND up.usuario.usuarioId = :usuarioId " +
                        "                AND up.estado = com.norday.conocimiento.model.EstadoPildora.DESCARTADA) " +
                        "ORDER BY c.orden, t.orden NULLS LAST, p.ordenTemario NULLS LAST, p.pildoraId",
                        Pildora.class)
                .setParameter("usuarioId", usuarioId)
                .setMaxResults(limite)
                .getResultList();
    }
}
