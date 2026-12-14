package com.norday.core.service;

import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Juntar (T-213): las apps que usó el invitado pasan a la cuenta (así la cuenta
 * ve los logros de las dos apps, D-93). En una app que ya tenía la cuenta, el
 * primer uso más antiguo y el último más reciente de los dos.
 */
@Component
public class FusionadorUsoApp implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        em.createNativeQuery("""
                INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso)
                SELECT :destino, app, primer_uso, ultimo_uso
                FROM usuario_app WHERE usuario_id = :invitado
                ON CONFLICT (usuario_id, app) DO UPDATE
                SET primer_uso = LEAST(usuario_app.primer_uso, EXCLUDED.primer_uso),
                    ultimo_uso = GREATEST(usuario_app.ultimo_uso, EXCLUDED.ultimo_uso)
                """)
                .setParameter("invitado", invitado.getUsuarioId())
                .setParameter("destino", destino.getUsuarioId())
                .executeUpdate();
    }
}
