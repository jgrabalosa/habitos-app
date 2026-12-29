package com.norday.conocimiento.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.FusionadorDatosUsuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Juntar (T-213): lo de Conocimiento del invitado pasa a la cuenta. Las
 * lecturas y las respuestas a los retos pasan todas; en lo que es uno por
 * píldora, categoría, reto o cuenta (el estado de cada píldora, las preferencias, las
 * valoraciones, el repaso de cada reto y el aviso), si los dos tienen, se queda el de la
 * cuenta. De cada subtema se queda lo encendido de la cuenta y lo mejor de los dos en
 * nivel abierto y medallas.
 */
@Component
public class FusionadorConocimiento implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Autowired
    private SubtemasService subtemasService;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        sql("UPDATE lectura_pildora SET usuario_id = :d WHERE usuario_id = :i", invitado, destino);
        sql("UPDATE respuesta_reto SET usuario_id = :d WHERE usuario_id = :i", invitado, destino);
        // La que el invitado tenía «por leer» sigue por leer aunque la cuenta la hubiera apartado.
        sql("UPDATE usuario_pildora c SET estado = 'EN_COLA', "
                + "fecha_ultima_interaccion = i.fecha_ultima_interaccion FROM usuario_pildora i "
                + "WHERE c.usuario_id = :d AND i.usuario_id = :i AND i.pildora_id = c.pildora_id "
                + "AND i.estado = 'EN_COLA' AND c.estado IN ('DESCARTADA', 'VISTA')", invitado, destino);
        sinRepetir("usuario_pildora", "pildora_id", invitado, destino);
        sinRepetir("usuario_categoria_preferencia", "categoria_id", invitado, destino);
        sinRepetir("valoracion_pildora", "pildora_id", invitado, destino);
        sinRepetir("usuario_reto", "reto_id", invitado, destino);
        // De cada subtema manda lo que eligió la cuenta, pero lo abierto y lo ganado no se pierde.
        sql("UPDATE usuario_temario c SET nivel_abierto = GREATEST(c.nivel_abierto, i.nivel_abierto), "
                + "medallas = GREATEST(c.medallas, i.medallas) FROM usuario_temario i "
                + "WHERE c.usuario_id = :d AND i.usuario_id = :i AND i.temario_id = c.temario_id", invitado, destino);
        sinRepetir("usuario_temario", "temario_id", invitado, destino);
        // Una fila por cuenta: la clave es el propio usuario.
        sql("UPDATE aviso_conocimiento SET usuario_id = :d WHERE usuario_id = :i "
                + "AND NOT EXISTS (SELECT 1 FROM aviso_conocimiento c WHERE c.usuario_id = :d)", invitado, destino);
        // Con las lecturas de los dos puede haber abierto o ganado algo más: queda guardado, sin celebrarlo.
        subtemasService.ponerAlDia(destino, null, Set.of());
    }

    /** Pasa las filas de [tabla] cuya [clave] la cuenta aún no tiene. */
    private void sinRepetir(String tabla, String clave, Usuario invitado, Usuario destino) {
        sql("UPDATE " + tabla + " o SET usuario_id = :d WHERE o.usuario_id = :i "
                + "AND NOT EXISTS (SELECT 1 FROM " + tabla + " c "
                + "WHERE c.usuario_id = :d AND c." + clave + " = o." + clave + ")",
                invitado, destino);
    }

    private void sql(String sql, Usuario invitado, Usuario destino) {
        em.createNativeQuery(sql)
                .setParameter("i", invitado.getUsuarioId())
                .setParameter("d", destino.getUsuarioId())
                .executeUpdate();
    }
}
