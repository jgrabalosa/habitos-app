package com.norday.habitos.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.FusionadorDatosUsuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Juntar (T-213): los hábitos del invitado pasan a la cuenta tal cual, y con
 * ellos todo lo que cuelga de cada hábito (registros, ritmos, objetivos, el
 * libro de hitos y las reversiones). También sus categorías propias y el
 * registro de avisos de la app.
 */
@Component
public class FusionadorHabitos implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        for (String sql : new String[] {
                "UPDATE habito SET propietario_id = :d WHERE propietario_id = :i",
                "UPDATE categoria SET creador_id = :d WHERE creador_id = :i",
                "UPDATE aviso_app SET usuario_id = :d WHERE usuario_id = :i"}) {
            em.createNativeQuery(sql)
                    .setParameter("i", invitado.getUsuarioId())
                    .setParameter("d", destino.getUsuarioId())
                    .executeUpdate();
        }
    }
}
