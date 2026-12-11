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
 */
@Component
public class FusionadorEnfoque implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        em.createNativeQuery("""
                UPDATE sesion_enfoque o SET usuario_ref = :d
                WHERE o.usuario_ref = :i
                  AND NOT EXISTS (
                      SELECT 1 FROM sesion_enfoque c
                      WHERE c.usuario_ref = :d
                        AND c.inicio_utc < o.inicio_utc + make_interval(secs => o.duracion_seg)
                        AND o.inicio_utc < c.inicio_utc + make_interval(secs => c.duracion_seg))
                """)
                .setParameter("i", invitado.getUsuarioId())
                .setParameter("d", destino.getUsuarioId())
                .executeUpdate();
    }
}
