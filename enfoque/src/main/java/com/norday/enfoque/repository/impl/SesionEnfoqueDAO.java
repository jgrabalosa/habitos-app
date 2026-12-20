package com.norday.enfoque.repository.impl;

import com.norday.core.model.Categoria;
import com.norday.enfoque.model.EstadoAporte;
import com.norday.enfoque.model.EstadoSesion;
import com.norday.enfoque.model.SesionEnfoque;
import com.norday.enfoque.repository.ISesionEnfoqueDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
@Transactional
public class SesionEnfoqueDAO implements ISesionEnfoqueDAO {

    private static final List<EstadoSesion> QUE_CUENTAN = List.of(EstadoSesion.COMPLETADA, EstadoSesion.TERMINADA);

    @PersistenceContext
    private EntityManager em;

    @Override
    public SesionEnfoque findByClave(UUID clave) {
        return em.createQuery("SELECT s FROM SesionEnfoque s WHERE s.clave = :clave", SesionEnfoque.class)
                .setParameter("clave", clave)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    @Override
    public SesionEnfoque findById(int id) {
        return em.find(SesionEnfoque.class, id);
    }

    @Override
    public SesionEnfoque releer(int id) {
        SesionEnfoque sesion = em.find(SesionEnfoque.class, id);
        if (sesion != null) {
            em.refresh(sesion);
        }
        return sesion;
    }

    @Override
    public Integer insertarSiClaveLibre(SesionEnfoque sesion) {
        List<?> ids = em.createNativeQuery(
                        "INSERT INTO sesion_enfoque (usuario_ref, clave, inicio_utc, duracion_seg,"
                                + " duracion_objetivo_min, estado, dia, destino_tipo, destino_ref,"
                                + " aporte_estado, aporte_motivo, minutos_aportados, monedas_aportadas,"
                                + " xp_aportada, logros_aportados, creado_en, categoria_ref, modo)"
                                + " VALUES (:usuario, CAST(:clave AS UUID), :inicio, :duracion, :objetivo,"
                                + " :estado, :dia, CAST(:destinoTipo AS VARCHAR(20)), CAST(:destinoRef AS BIGINT),"
                                + " :aporteEstado, CAST(:aporteMotivo AS VARCHAR(40)), :minutosAportados,"
                                + " :monedas, :xp, CAST(:logros AS VARCHAR(1000)), :creadoEn, CAST(:categoria AS INTEGER),"
                                + " :modo)"
                                + " ON CONFLICT (clave) DO NOTHING"
                                + " RETURNING id")
                .setParameter("usuario", sesion.getUsuario().getUsuarioId())
                .setParameter("clave", sesion.getClave().toString())
                .setParameter("inicio", sesion.getInicioUtc())
                .setParameter("duracion", sesion.getDuracionSeg())
                .setParameter("objetivo", sesion.getDuracionObjetivoMin())
                .setParameter("estado", sesion.getEstado().name())
                .setParameter("dia", Date.valueOf(sesion.getDia()))
                .setParameter("destinoTipo", sesion.getDestinoTipo())
                .setParameter("destinoRef", sesion.getDestinoRef())
                .setParameter("aporteEstado", sesion.getAporteEstado().name())
                .setParameter("aporteMotivo", sesion.getAporteMotivo())
                .setParameter("minutosAportados", sesion.getMinutosAportados())
                .setParameter("monedas", sesion.getMonedasAportadas())
                .setParameter("xp", sesion.getXpAportada())
                .setParameter("logros", sesion.getLogrosAportados())
                .setParameter("creadoEn", sesion.getCreadoEn())
                .setParameter("categoria", sesion.getCategoria() == null ? null
                        : sesion.getCategoria().getCategoriaId())
                .setParameter("modo", sesion.getModo().name())
                .getResultList();
        return ids.isEmpty() ? null : ((Number) ids.get(0)).intValue();
    }

    @Override
    public boolean haySolape(int usuarioId, LocalDateTime inicio, LocalDateTime fin) {
        List<?> filas = em.createNativeQuery(
                        "SELECT 1 FROM sesion_enfoque WHERE usuario_ref = :usuario"
                                + " AND inicio_utc < :fin"
                                + " AND :inicio < inicio_utc + make_interval(secs => duracion_seg)"
                                + " LIMIT 1")
                .setParameter("usuario", usuarioId)
                .setParameter("inicio", inicio)
                .setParameter("fin", fin)
                .getResultList();
        return !filas.isEmpty();
    }

    // El orden de precedencia, en el propio UPDATE: comprobarlo antes en Java
    // dejaría un hueco entre leer y escribir. SIN_DESTINO no entra (99): una
    // sesión sin destino no recibe resultados.
    @Override
    public boolean guardarAporte(int sesionId, EstadoAporte estado, String motivo, int minutosAportados,
                                 int monedas, int xp, String logros) {
        int filas = em.createNativeQuery(
                        "UPDATE sesion_enfoque SET aporte_estado = :estado,"
                                + " aporte_motivo = CAST(:motivo AS VARCHAR(40)), minutos_aportados = :minutos,"
                                + " monedas_aportadas = :monedas, xp_aportada = :xp,"
                                + " logros_aportados = CAST(:logros AS VARCHAR(1000))"
                                + " WHERE id = :id AND (CASE aporte_estado WHEN 'PENDIENTE' THEN 0"
                                + " WHEN 'RECHAZADO' THEN 1 WHEN 'REPETIDO' THEN 2 WHEN 'ACEPTADO' THEN 3"
                                + " ELSE 99 END) < :rango")
                .setParameter("estado", estado.name())
                .setParameter("motivo", motivo)
                .setParameter("minutos", minutosAportados)
                .setParameter("monedas", monedas)
                .setParameter("xp", xp)
                .setParameter("logros", logros)
                .setParameter("id", sesionId)
                .setParameter("rango", rango(estado))
                .executeUpdate();
        return filas > 0;
    }

    /** El rango de un resultado: gana a los que tienen un rango menor. */
    private static int rango(EstadoAporte estado) {
        return switch (estado) {
            case RECHAZADO -> 1;
            case REPETIDO -> 2;
            case ACEPTADO -> 3;
            case PENDIENTE, SIN_DESTINO -> throw new IllegalArgumentException("No es un resultado: " + estado);
        };
    }

    @Override
    public void guardarPremio(int sesionId, int monedas, int xp, String logros, boolean tope) {
        em.createNativeQuery(
                        "UPDATE sesion_enfoque SET premio_monedas = :monedas, premio_xp = :xp,"
                                + " premio_logros = CAST(:logros AS VARCHAR(1000)), premio_tope = :tope"
                                + " WHERE id = :id")
                .setParameter("monedas", monedas)
                .setParameter("xp", xp)
                .setParameter("logros", logros)
                .setParameter("tope", tope)
                .setParameter("id", sesionId)
                .executeUpdate();
    }

    @Override
    public int[] premiadoDelDia(int usuarioId, LocalDate dia) {
        Object[] fila = (Object[]) em.createNativeQuery(
                        "SELECT COALESCE(SUM(premio_monedas), 0), COALESCE(SUM(premio_xp), 0)"
                                + " FROM sesion_enfoque WHERE usuario_ref = :usuario AND dia = :dia")
                .setParameter("usuario", usuarioId)
                .setParameter("dia", Date.valueOf(dia))
                .getSingleResult();
        return new int[]{((Number) fila[0]).intValue(), ((Number) fila[1]).intValue()};
    }

    // Los minutos de una sesión son los enteros transcurridos, como
    // SesionEnfoque.minutos(): en SQL, la división entera de duracion_seg.
    @Override
    public int minutosDelDia(int usuarioId, LocalDate dia) {
        return ((Number) em.createNativeQuery(
                        "SELECT COALESCE(SUM(duracion_seg / 60), 0) FROM sesion_enfoque"
                                + " WHERE usuario_ref = :usuario AND dia = :dia AND estado IN ('COMPLETADA', 'TERMINADA')")
                .setParameter("usuario", usuarioId)
                .setParameter("dia", Date.valueOf(dia))
                .getSingleResult()).intValue();
    }

    @Override
    public int completadasDelDia(int usuarioId, LocalDate dia) {
        return ((Number) em.createNativeQuery(
                        "SELECT COUNT(*) FROM sesion_enfoque"
                                + " WHERE usuario_ref = :usuario AND dia = :dia AND estado = 'COMPLETADA'")
                .setParameter("usuario", usuarioId)
                .setParameter("dia", Date.valueOf(dia))
                .getSingleResult()).intValue();
    }

    @Override
    public int diasConSesion(int usuarioId) {
        return ((Number) em.createNativeQuery(
                        "SELECT COUNT(DISTINCT dia) FROM sesion_enfoque"
                                + " WHERE usuario_ref = :usuario AND estado IN ('COMPLETADA', 'TERMINADA')")
                .setParameter("usuario", usuarioId)
                .getSingleResult()).intValue();
    }

    @Override
    public void guardarValoracion(int sesionId, Integer valoracion, String nota) {
        em.createNativeQuery("UPDATE sesion_enfoque SET valoracion = :v, nota = :n WHERE id = :id")
                .setParameter("v", valoracion)
                .setParameter("n", nota)
                .setParameter("id", sesionId)
                .executeUpdate();
    }

    @Override
    public void guardarCategoria(int sesionId, Integer categoriaId) {
        em.createNativeQuery("UPDATE sesion_enfoque SET categoria_ref = :c WHERE id = :id")
                .setParameter("c", categoriaId)
                .setParameter("id", sesionId)
                .executeUpdate();
    }

    @Override
    public int duracionObjetivoMaxCompletada(int usuarioId) {
        return ((Number) em.createNativeQuery(
                        "SELECT COALESCE(MAX(CASE WHEN modo = 'CRONOMETRO' THEN duracion_seg / 60"
                                + " ELSE duracion_objetivo_min END), 0) FROM sesion_enfoque"
                                + " WHERE usuario_ref = :usuario AND estado = 'COMPLETADA'")
                .setParameter("usuario", usuarioId)
                .getSingleResult()).intValue();
    }

    @Override
    public long minutosTotales(int usuarioId) {
        return ((Number) em.createNativeQuery(
                        "SELECT COALESCE(SUM(duracion_seg / 60), 0) FROM sesion_enfoque"
                                + " WHERE usuario_ref = :usuario AND estado IN ('COMPLETADA', 'TERMINADA')")
                .setParameter("usuario", usuarioId)
                .getSingleResult()).longValue();
    }

    @Override
    public List<EstadoSesion> ultimosEstados(int usuarioId, int cuantas) {
        return em.createQuery(
                        "SELECT s.estado FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                                + " ORDER BY s.inicioUtc DESC, s.id DESC", EstadoSesion.class)
                .setParameter("usuario", usuarioId)
                .setMaxResults(cuantas)
                .getResultList();
    }

    @Override
    public LocalDate ultimoDiaQueCuentaAntesDe(int usuarioId, LocalDate dia) {
        return em.createQuery(
                        "SELECT MAX(s.dia) FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                                + " AND s.estado IN :estados AND s.dia < :dia", LocalDate.class)
                .setParameter("usuario", usuarioId)
                .setParameter("estados", QUE_CUENTAN)
                .setParameter("dia", dia)
                .getSingleResult();
    }

    @Override
    public int diasQueCuentanDesde(int usuarioId, LocalDate desde) {
        return em.createQuery(
                        "SELECT COUNT(DISTINCT s.dia) FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                                + " AND s.estado IN :estados AND s.dia >= :desde", Long.class)
                .setParameter("usuario", usuarioId)
                .setParameter("estados", QUE_CUENTAN)
                .setParameter("desde", desde)
                .getSingleResult().intValue();
    }

    @Override
    public boolean hayQueCuentaDesde(int usuarioId, LocalDate desde) {
        return !em.createQuery(
                        "SELECT s.id FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                                + " AND s.estado IN :estados AND s.dia >= :desde", Integer.class)
                .setParameter("usuario", usuarioId)
                .setParameter("estados", QUE_CUENTAN)
                .setParameter("desde", desde)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }

    @Override
    public List<SesionEnfoque> findByUsuarioEntre(int usuarioId, LocalDate desde, LocalDate hasta) {
        return em.createQuery(
                        "SELECT s FROM SesionEnfoque s LEFT JOIN FETCH s.categoria WHERE s.usuario.usuarioId = :usuario"
                                + " AND s.dia BETWEEN :desde AND :hasta ORDER BY s.inicioUtc", SesionEnfoque.class)
                .setParameter("usuario", usuarioId)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    @Override
    public List<LocalDate> diasQueCuentanHasta(int usuarioId, LocalDate hasta) {
        return em.createQuery(
                        "SELECT DISTINCT s.dia FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                                + " AND s.estado IN :estados AND s.dia <= :hasta ORDER BY s.dia DESC", LocalDate.class)
                .setParameter("usuario", usuarioId)
                .setParameter("estados", QUE_CUENTAN)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    @Override
    public List<SesionEnfoque> pagina(int usuarioId, int pagina, int tamano, Integer categoria) {
        var consulta = em.createQuery(
                        "SELECT s FROM SesionEnfoque s LEFT JOIN FETCH s.categoria WHERE s.usuario.usuarioId = :usuario"
                                + DEL_HISTORIAL + filtroCategoria(categoria)
                                + " ORDER BY s.inicioUtc DESC, s.id DESC", SesionEnfoque.class)
                .setParameter("usuario", usuarioId)
                .setParameter("perdida", EstadoSesion.PERDIDA);
        if (categoria != null && categoria > 0) {
            consulta.setParameter("categoria", categoria);
        }
        return consulta
                // En long y con toIntExact: si algún día crecen los límites,
                // un desbordamiento lanza en vez de servir otra página.
                .setFirstResult(Math.toIntExact((long) pagina * tamano))
                .setMaxResults(tamano)
                .getResultList();
    }

    @Override
    public long contar(int usuarioId, Integer categoria) {
        var consulta = em.createQuery("SELECT COUNT(s) FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                        + DEL_HISTORIAL + filtroCategoria(categoria), Long.class)
                .setParameter("usuario", usuarioId)
                .setParameter("perdida", EstadoSesion.PERDIDA);
        if (categoria != null && categoria > 0) {
            consulta.setParameter("categoria", categoria);
        }
        return consulta.getSingleResult();
    }

    @Override
    public List<Categoria> categoriasDelHistorial(int usuarioId) {
        return em.createQuery("SELECT DISTINCT c FROM SesionEnfoque s JOIN s.categoria c"
                        + " WHERE s.usuario.usuarioId = :usuario" + DEL_HISTORIAL, Categoria.class)
                .setParameter("usuario", usuarioId)
                .setParameter("perdida", EstadoSesion.PERDIDA)
                .getResultList();
    }

    @Override
    public boolean hayHistorialSinCategoria(int usuarioId) {
        return em.createQuery("SELECT COUNT(s) FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario"
                        + DEL_HISTORIAL + " AND s.categoria IS NULL", Long.class)
                .setParameter("usuario", usuarioId)
                .setParameter("perdida", EstadoSesion.PERDIDA)
                .getSingleResult() > 0;
    }

    /** Lo que sale en el historial: todo menos las perdidas (Quim, 18-dic). */
    private static final String DEL_HISTORIAL = " AND s.estado <> :perdida";

    /** El filtro de categoría del historial: null, ninguno; 0, sin categoría; otra, esa. */
    private static String filtroCategoria(Integer categoria) {
        if (categoria == null) return "";
        return categoria == 0 ? " AND s.categoria IS NULL" : " AND s.categoria.categoriaId = :categoria";
    }

    @Override
    public List<SesionEnfoque> findByUsuario(int usuarioId) {
        return em.createQuery(
                        "SELECT s FROM SesionEnfoque s LEFT JOIN FETCH s.categoria WHERE s.usuario.usuarioId = :usuario"
                                + " ORDER BY s.inicioUtc, s.id", SesionEnfoque.class)
                .setParameter("usuario", usuarioId)
                .getResultList();
    }

    @Override
    public void deleteByUsuario(int usuarioId) {
        em.createQuery("DELETE FROM SesionEnfoque s WHERE s.usuario.usuarioId = :usuario")
                .setParameter("usuario", usuarioId)
                .executeUpdate();
    }
}
