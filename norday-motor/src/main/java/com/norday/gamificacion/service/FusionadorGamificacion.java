package com.norday.gamificacion.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.FusionadorDatosUsuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Juntar (T-213), lo del motor de gamificación:
 * <ul>
 *   <li>las monedas se suman: los movimientos del invitado pasan a la cuenta;</li>
 *   <li>los logros que la cuenta no tiene pasan con su fecha; en los que tiene
 *       los dos, la fecha más antigua;</li>
 *   <li>lo que se gasta (tipo CONSUMIBLE) suma cantidades; lo único que la
 *       cuenta no tiene pasa sin poner; lo que ya tiene no se duplica;</li>
 *   <li>el recetario: las comidas que la cuenta no ha probado pasan; en las
 *       que han probado los dos, las veces se suman y la primera vez es la más
 *       antigua;</li>
 *   <li>Nori: se queda el de la cuenta (nombre, fase elegida, lo puesto y el
 *       cuarto) con la experiencia del invitado sumada. Sin Nori en la cuenta,
 *       pasa el del invitado.</li>
 * </ul>
 * Lo que no pasa lo borra el limpiador al borrar al invitado.
 */
@Component
public class FusionadorGamificacion implements FusionadorDatosUsuario {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        int i = invitado.getUsuarioId();
        int d = destino.getUsuarioId();

        sql("UPDATE usuario_moneda SET usuario_id = :d WHERE usuario_id = :i", i, d);

        sql("""
                UPDATE usuario_logro c SET fecha_conseguido = o.fecha_conseguido
                FROM usuario_logro o
                WHERE c.usuario_id = :d AND o.usuario_id = :i AND o.logro_id = c.logro_id
                  AND o.fecha_conseguido < c.fecha_conseguido
                """, i, d);
        sql("""
                UPDATE usuario_logro o SET usuario_id = :d
                WHERE o.usuario_id = :i
                  AND NOT EXISTS (SELECT 1 FROM usuario_logro c
                                  WHERE c.usuario_id = :d AND c.logro_id = o.logro_id)
                """, i, d);

        // Lo que se gasta: suma en la fila de la cuenta, si la tiene.
        sql("""
                UPDATE usuario_producto c SET cantidad = c.cantidad + o.cantidad
                FROM usuario_producto o, producto p
                WHERE c.usuario_id = :d AND o.usuario_id = :i
                  AND o.producto_id = c.producto_id
                  AND p.producto_id = c.producto_id AND p.tipo = 'CONSUMIBLE'
                """, i, d);
        // Lo que la cuenta no tiene pasa entero, sin poner (se queda lo que
        // tiene puesto la cuenta).
        sql("""
                UPDATE usuario_producto o SET usuario_id = :d, equipado = FALSE
                WHERE o.usuario_id = :i
                  AND NOT EXISTS (SELECT 1 FROM usuario_producto c
                                  WHERE c.usuario_id = :d AND c.producto_id = o.producto_id)
                """, i, d);
        // Lo puesto del invitado apuntaba a esas filas: fuera, antes de que
        // su limpiador borre lo demás.
        sql("DELETE FROM usuario_equipado WHERE usuario_id = :i", i, d, false);

        sql("""
                UPDATE comida_probada c
                SET veces = c.veces + o.veces,
                    primera_vez = LEAST(c.primera_vez, o.primera_vez)
                FROM comida_probada o
                WHERE c.usuario_id = :d AND o.usuario_id = :i AND o.producto_id = c.producto_id
                """, i, d);
        sql("""
                UPDATE comida_probada o SET usuario_id = :d
                WHERE o.usuario_id = :i
                  AND NOT EXISTS (SELECT 1 FROM comida_probada c
                                  WHERE c.usuario_id = :d AND c.producto_id = o.producto_id)
                """, i, d);

        sql("""
                UPDATE mascota c SET experiencia = c.experiencia + o.experiencia
                FROM mascota o
                WHERE c.usuario_id = :d AND o.usuario_id = :i
                """, i, d);
        sql("""
                UPDATE mascota o SET usuario_id = :d
                WHERE o.usuario_id = :i
                  AND NOT EXISTS (SELECT 1 FROM mascota c WHERE c.usuario_id = :d)
                """, i, d);
    }

    private void sql(String sql, int invitado, int destino) {
        sql(sql, invitado, destino, true);
    }

    private void sql(String sql, int invitado, int destino, boolean conDestino) {
        var q = em.createNativeQuery(sql).setParameter("i", invitado);
        if (conDestino) {
            q.setParameter("d", destino);
        }
        q.executeUpdate();
    }
}
