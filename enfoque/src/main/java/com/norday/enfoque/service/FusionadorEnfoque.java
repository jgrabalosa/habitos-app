package com.norday.enfoque.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.FusionadorDatosUsuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Juntar (T-213): las sesiones de Norday Focus del invitado pasan a la cuenta,
 * salvo las que se solapen con una de la cuenta (dos sesiones a la vez no
 * pueden ser de la misma persona): ahí se queda la de la cuenta y la del
 * invitado la borra su limpiador.
 *
 * Las etiquetas (T-216a), antes que las sesiones:
 * <ol>
 *   <li>Si la cuenta ya tiene una no archivada con el mismo nombre (sin
 *       distinguir mayúsculas), las sesiones del invitado pasan a la de la
 *       cuenta y la del invitado se archiva. Se archiva antes de moverla: el
 *       índice único parcial de la V49 no deja dos activas con el mismo
 *       nombre en la misma cuenta.</li>
 *   <li>Todas las del invitado pasan a la cuenta, también las archivadas
 *       (las sesiones que las llevan las conservan), detrás de las de la
 *       cuenta en el orden.</li>
 *   <li>Si así la cuenta pasa de las doce sin archivar, las que sobran de las
 *       que vienen del invitado pasan archivadas (las últimas en el orden).
 *       Las de la cuenta no se tocan nunca: van todas delante.</li>
 * </ol>
 * Las dos cuentas ya están bloqueadas (juntarInvitado).
 */
@Component
public class FusionadorEnfoque implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        int i = invitado.getUsuarioId();
        int d = destino.getUsuarioId();

        // 1. Las del mismo nombre: sus sesiones, a la de la cuenta; ella, archivada.
        em.createNativeQuery("""
                UPDATE sesion_enfoque s SET etiqueta_ref = c.id
                FROM etiqueta_enfoque o, etiqueta_enfoque c
                WHERE s.etiqueta_ref = o.id
                  AND o.usuario_ref = :i AND NOT o.archivada
                  AND c.usuario_ref = :d AND NOT c.archivada
                  AND lower(c.nombre) = lower(o.nombre)
                """)
                .setParameter("i", i)
                .setParameter("d", d)
                .executeUpdate();
        em.createNativeQuery("""
                UPDATE etiqueta_enfoque o SET archivada = TRUE
                WHERE o.usuario_ref = :i AND NOT o.archivada
                  AND EXISTS (
                      SELECT 1 FROM etiqueta_enfoque c
                      WHERE c.usuario_ref = :d AND NOT c.archivada
                        AND lower(c.nombre) = lower(o.nombre))
                """)
                .setParameter("i", i)
                .setParameter("d", d)
                .executeUpdate();

        // 2. Todas a la cuenta, detrás de las suyas.
        em.createNativeQuery("""
                UPDATE etiqueta_enfoque SET usuario_ref = :d,
                    orden = orden + 1 + COALESCE(
                        (SELECT MAX(c.orden) FROM etiqueta_enfoque c
                         WHERE c.usuario_ref = :d AND NOT c.archivada), -1)
                WHERE usuario_ref = :i
                """)
                .setParameter("i", i)
                .setParameter("d", d)
                .executeUpdate();

        // 3. Por encima de doce, las que sobran de las que han llegado.
        em.createNativeQuery("""
                UPDATE etiqueta_enfoque SET archivada = TRUE
                WHERE id IN (
                    SELECT t.id FROM (
                        SELECT e.id, row_number() OVER (ORDER BY e.orden, e.id) AS puesto
                        FROM etiqueta_enfoque e
                        WHERE e.usuario_ref = :d AND NOT e.archivada) t
                    WHERE t.puesto > :maximo)
                """)
                .setParameter("d", d)
                .setParameter("maximo", EtiquetaEnfoqueService.MAXIMO_ACTIVAS)
                .executeUpdate();

        // Las sesiones.
        em.createNativeQuery("""
                UPDATE sesion_enfoque o SET usuario_ref = :d
                WHERE o.usuario_ref = :i
                  AND NOT EXISTS (
                      SELECT 1 FROM sesion_enfoque c
                      WHERE c.usuario_ref = :d
                        AND c.inicio_utc < o.inicio_utc + make_interval(secs => o.duracion_seg)
                        AND o.inicio_utc < c.inicio_utc + make_interval(secs => c.duracion_seg))
                """)
                .setParameter("i", i)
                .setParameter("d", d)
                .executeUpdate();
    }
}
