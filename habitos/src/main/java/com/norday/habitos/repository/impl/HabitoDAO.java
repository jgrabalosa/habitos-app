package com.norday.habitos.repository.impl;

import com.norday.core.model.Usuario;
import com.norday.habitos.model.Habito;
import com.norday.habitos.repository.IHabitoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Repository
@Transactional
public class HabitoDAO implements IHabitoDAO {

    @PersistenceContext
    private EntityManager em;

    /** Tope de espera del bloqueo (ver bloquear). */
    @org.springframework.beans.factory.annotation.Value("${norday.bloqueo.espera-maxima:10s}")
    private String esperaMaximaBloqueo;

    @Override
    public void save(Habito habito) {
        em.persist(habito);
    }

    @Override
    public Habito findById(int id) {
        return em.find(Habito.class, id);
    }

    @Override
    public List<Habito> findByPropietario(Usuario propietario) {
        return em.createQuery(
                        "SELECT h FROM Habito h WHERE h.propietario = :propietario ORDER BY h.nombre", Habito.class)
                .setParameter("propietario", propietario)
                .getResultList();
    }

    @Override
    public List<Habito> findActivos(Usuario propietario) {
        return em.createQuery(
                        "SELECT h FROM Habito h WHERE h.propietario = :propietario AND h.activo = true ORDER BY h.nombre", Habito.class)
                .setParameter("propietario", propietario)
                .getResultList();
    }

    @Override
    public void update(Habito habito) {
        em.merge(habito);
    }

    @Override
    public void delete(int id) {
        Habito habito = findById(id);
        if (habito != null) {
            em.remove(habito);
        }
    }

    @Override
    public int cambiarCategoria(int de, int a) {
        return em.createNativeQuery("UPDATE habito SET tipo_id = :a WHERE tipo_id = :de")
                .setParameter("de", de)
                .setParameter("a", a)
                .executeUpdate();
    }

    @Override
    public int quitarCategoria(int categoriaId) {
        return em.createQuery("UPDATE Habito h SET h.tipo = null WHERE h.tipo.categoriaId = :categoriaId")
                .setParameter("categoriaId", categoriaId)
                .executeUpdate();
    }

    @Override
    public List<Habito> findTodosActivos() {
        // JOIN FETCH del propietario a propósito: los schedulers que usan
        // este método (NotificacionScheduler, AvisosAppScheduler) leen
        // habito.getPropietario() fuera de la sesión de Hibernate. Con el
        // propietario en LAZY y sin este fetch, lanzan
        // LazyInitializationException y abortan el envío de notificaciones.
        return em.createQuery(
                        "SELECT h FROM Habito h JOIN FETCH h.propietario WHERE h.activo = true", Habito.class)
                .getResultList();
    }

    // Un UPDATE de las columnas del objetivo y no un merge del hábito: el
    // merge (o el flush de una entidad de la sesión) escribe todas las
    // columnas con lo que hay en memoria, y una lectura que leyó el hábito
    // antes de una pausa o de un cambio de nombre lo devolvía activo y con
    // el nombre viejo. Condicional a las cinco columnas que tiene en memoria:
    // si un PUT las ha cambiado entretanto, la lectura vieja no lo deshace.
    // Los que pueden ser null se comparan aparte (= null nunca casa).
    @Override
    public boolean actualizarObjetivo(Habito habito, com.norday.habitos.model.Objetivo nuevo) {
        int filas = em.createQuery("UPDATE Habito h SET h.unidad = :unidad, h.minutosObjetivo = :minutos, "
                        + "h.frecuencia = :frecuencia, h.meta = :meta, h.diasSemana = :dias "
                        + "WHERE h.habitoId = :id AND h.unidad = :unidadAntes AND h.frecuencia = :frecuenciaAntes "
                        + "AND h.meta = :metaAntes "
                        + "AND ((:minutosAntesNulo = true AND h.minutosObjetivo IS NULL) "
                        + "OR h.minutosObjetivo = :minutosAntes) "
                        + "AND ((:diasAntesNulo = true AND h.diasSemana IS NULL) OR h.diasSemana = :diasAntes)")
                .setParameter("unidad", nuevo.unidad())
                .setParameter("minutos", nuevo.minutosObjetivo())
                .setParameter("frecuencia", nuevo.frecuencia())
                .setParameter("meta", nuevo.meta())
                .setParameter("dias", nuevo.diasSemana())
                .setParameter("id", habito.getHabitoId())
                .setParameter("unidadAntes", habito.getUnidad())
                .setParameter("frecuenciaAntes", habito.getFrecuencia())
                .setParameter("metaAntes", habito.getMeta())
                .setParameter("minutosAntesNulo", habito.getMinutosObjetivo() == null)
                .setParameter("minutosAntes", habito.getMinutosObjetivo() != null ? habito.getMinutosObjetivo() : -1)
                .setParameter("diasAntesNulo", habito.getDiasSemana() == null)
                .setParameter("diasAntes", habito.getDiasSemana() != null ? habito.getDiasSemana() : "")
                .executeUpdate();
        return filas == 1;
    }

    // Releer y no poner los valores a mano: así tampoco queda en memoria nada
    // viejo que un flush posterior pudiera escribir. Uno que no está en la
    // sesión no se puede releer; se le pone el objetivo en memoria.
    @Override
    public void releer(Habito habito, com.norday.habitos.model.Objetivo siNoEstaEnLaSesion) {
        if (em.contains(habito)) {
            em.refresh(habito);
        } else {
            habito.setUnidad(siNoEstaEnLaSesion.unidad());
            habito.setMinutosObjetivo(siNoEstaEnLaSesion.minutosObjetivo());
            habito.setFrecuencia(siNoEstaEnLaSesion.frecuencia());
            habito.setMeta(siNoEstaEnLaSesion.meta());
            habito.setDiasSemana(siNoEstaEnLaSesion.diasSemana());
        }
    }

    // PESSIMISTIC_WRITE es SELECT … FOR UPDATE en Postgres: otra transacción
    // que quiera el mismo bloqueo espera a que esta termine.
    //
    // refresh y no find con bloqueo: si el hábito ya estaba en la sesión (el
    // controlador lo lee antes, con open-in-view), find solo pide el bloqueo
    // y deja los valores que se leyeron antes de esperar, viejos si otro los
    // ha cambiado entretanto (una pausa, un objetivo nuevo). refresh los
    // vuelve a leer en la misma consulta que bloquea.
    @Override
    public Habito bloquear(int habitoId) {
        Habito habito = em.find(Habito.class, habitoId);
        if (habito == null) return null;
        // Con tope, como el bloqueo del usuario (IUsuarioDAO.bloquear).
        em.createNativeQuery("SELECT set_config('lock_timeout', :espera, true)")
                .setParameter("espera", esperaMaximaBloqueo)
                .getSingleResult();
        try {
            em.refresh(habito, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        } catch (jakarta.persistence.EntityNotFoundException e) {
            // Estaba en la sesión, pero otro lo ha borrado mientras esperaba.
            em.detach(habito);
            return null;
        }
        return habito;
    }
}
