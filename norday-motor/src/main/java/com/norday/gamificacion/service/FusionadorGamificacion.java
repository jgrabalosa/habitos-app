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
 *       pasa el del invitado;</li>
 *   <li>los regalos (D-125, F12): un regalo del invitado (un movimiento
 *       REGALO) no pasa si la cuenta ya recibió ese mismo regalo; la
 *       identidad regalada no pasa nunca (la cuenta se queda con la suya), ni
 *       su logro con sus monedas. Lo comprado pasa siempre. Ver
 *       {@link #quitarRegalosQueNoPasan}.</li>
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

        // Lo puesto del invitado apunta a sus filas de usuario_producto: fuera
        // antes de tocarlas (lo que pasa llega sin poner; se queda lo que
        // tiene puesto la cuenta).
        sql("DELETE FROM usuario_equipado WHERE usuario_id = :i", i, d, false);
        quitarRegalosQueNoPasan(i, d);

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

    /**
     * Borra del invitado lo que no pasa por ser un regalo (D-125, F12), antes
     * de mover lo demás. Un regalo es un movimiento REGALO con el producto en
     * {@code referencia_id} (la identidad, la comida y la alfombra de
     * bienvenida, lo que cuesta 0, lo que se otorga). No pasa:
     * <ul>
     *   <li><b>la identidad regalada</b> (categoría Tema), nunca: la cuenta se
     *       queda con la suya. Tampoco su logro (IDENTIDAD_ + el código sin
     *       TEMA_) ni las monedas de ese logro;</li>
     *   <li><b>cualquier otro regalo que la cuenta ya recibió</b> (un REGALO
     *       suyo con el mismo producto): lo único no pasa y, de lo que se
     *       gasta, se descuentan las unidades regaladas (nunca por debajo de
     *       cero: si se las comió, no queda nada que quitar);</li>
     *   <li>y los movimientos REGALO de todo eso (son de 0 monedas: así el
     *       historial de la cuenta no enseña regalos que no tiene).</li>
     * </ul>
     * Lo comprado no es un regalo y pasa siempre, con sus monedas. Lo que se
     * borra aquí lo habría borrado igual el limpiador al borrar al invitado.
     */
    private void quitarRegalosQueNoPasan(int i, int d) {
        // Un regalo del invitado que no pasa: identidad, o la cuenta tuvo el mismo.
        String noPasa = "(p.categoria = :tema OR EXISTS (SELECT 1 FROM usuario_moneda c "
                + "WHERE c.usuario_id = :d AND c.origen = 'REGALO' AND c.referencia_id = p.producto_id))";

        // 1. El logro de la identidad regalada y sus monedas (antes de borrar
        //    los REGALO, que dicen cuál fue).
        String logrosDeIdentidadRegalada = """
                SELECT l.logro_id FROM logro l
                JOIN producto p ON l.codigo = 'IDENTIDAD_' || substring(p.codigo FROM 6)
                JOIN usuario_moneda r ON r.referencia_id = p.producto_id
                WHERE r.usuario_id = :i AND r.origen = 'REGALO'
                  AND p.categoria = :tema AND p.codigo LIKE 'TEMA\\_%'
                """;
        conTema("DELETE FROM usuario_moneda WHERE usuario_id = :i AND origen = 'LOGRO' AND referencia_id IN ("
                + logrosDeIdentidadRegalada + ")", i, d, false);
        conTema("DELETE FROM usuario_logro WHERE usuario_id = :i AND logro_id IN ("
                + logrosDeIdentidadRegalada + ")", i, d, false);

        // 2. De lo que se gasta, las unidades regaladas que la cuenta ya tuvo.
        sql("""
                UPDATE usuario_producto o
                SET cantidad = GREATEST(0, o.cantidad - (SELECT count(*) FROM usuario_moneda r
                    WHERE r.usuario_id = :i AND r.origen = 'REGALO' AND r.referencia_id = o.producto_id))
                FROM producto p
                WHERE o.usuario_id = :i AND p.producto_id = o.producto_id AND p.tipo = 'CONSUMIBLE'
                  AND EXISTS (SELECT 1 FROM usuario_moneda c
                              WHERE c.usuario_id = :d AND c.origen = 'REGALO' AND c.referencia_id = o.producto_id)
                """, i, d);

        // 3. Lo único regalado que no pasa.
        conTema("""
                DELETE FROM usuario_producto o USING producto p
                WHERE o.usuario_id = :i AND p.producto_id = o.producto_id AND p.tipo <> 'CONSUMIBLE'
                  AND EXISTS (SELECT 1 FROM usuario_moneda r
                              WHERE r.usuario_id = :i AND r.origen = 'REGALO' AND r.referencia_id = o.producto_id)
                  AND """ + noPasa, i, d, true);

        // 4. Los movimientos REGALO de lo que no pasa.
        conTema("DELETE FROM usuario_moneda m USING producto p "
                + "WHERE m.usuario_id = :i AND m.origen = 'REGALO' AND p.producto_id = m.referencia_id AND "
                + noPasa, i, d, true);
    }

    private void conTema(String sql, int invitado, int destino, boolean conDestino) {
        var q = em.createNativeQuery(sql).setParameter("i", invitado)
                .setParameter("tema", ProductoService.CATEGORIA_IDENTIDAD);
        if (conDestino) {
            q.setParameter("d", destino);
        }
        q.executeUpdate();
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
