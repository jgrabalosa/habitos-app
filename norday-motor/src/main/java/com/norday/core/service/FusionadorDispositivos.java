package com.norday.core.service;

import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Juntar (T-213): los tokens de avisos del invitado pasan a la cuenta en las
 * apps en que la cuenta no tiene ninguno (el móvil del invitado es el que va a
 * usar la cuenta a partir de ahora). Donde la cuenta ya tiene token se queda el
 * suyo; el del invitado lo borra su limpiador.
 */
@Component
public class FusionadorDispositivos implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        em.createNativeQuery("""
                UPDATE usuario_dispositivo d SET usuario_ref = :destino
                WHERE d.usuario_ref = :invitado
                  AND NOT EXISTS (SELECT 1 FROM usuario_dispositivo c
                                  WHERE c.usuario_ref = :destino AND c.app_id = d.app_id)
                """)
                .setParameter("invitado", invitado.getUsuarioId())
                .setParameter("destino", destino.getUsuarioId())
                .executeUpdate();
    }
}
