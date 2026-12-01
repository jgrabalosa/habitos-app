-- Los sitios de la casa de Nori, T-109a (1-dic-2026).
--
-- Marketing cierra cómo se monta la escena: Derecha desaparece (su hueco
-- queda para una estantería futura) y entra Rincon (pequeño, delante a la
-- derecha). La lámpara de pie pasa a Izquierda. El bonsái, la pila de libros y
-- el farolillo pasan a Rincon. El sitio de un objeto es producto.categoria, y
-- lo puesto vive en usuario_equipado (V29, clave primaria usuario_id +
-- categoria). El initializer solo crea lo que no existe: no cambia la
-- categoría de un producto ya sembrado, por eso esta migración.
--
-- Se puede ejecutar dos veces: cada paso mira lo que queda por mover (por la
-- categoría de la fila de usuario_equipado), y a la segunda no queda nada.
--
-- Nadie pierde ningún objeto: usuario_producto solo cambia en equipado.

-- 1. Con los sitios nuevos, dos objetos puestos podrían caer en el mismo
--    sitio. Se queda puesto el que ya estaba en él, y en Rincon, que es nuevo,
--    el que venía de Derecha. Pierden el sitio:
--      - la lámpara (en Derecha) de quien tiene algo puesto en Izquierda que no
--        sea el bonsái (el bonsái se va a Rincon y deja Izquierda libre);
--      - el bonsái (en Izquierda) de quien tiene puestos los libros o el
--        farolillo en Derecha.
--    Primero se marcan como no puestos, mientras su fila de usuario_equipado
--    sigue ahí para poder reconocerlos.
UPDATE usuario_producto
SET equipado = FALSE
WHERE usuario_producto_id IN (
    SELECT ue.usuario_producto_id
    FROM usuario_equipado ue
    JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE (ue.categoria = 'Derecha'
           AND p.codigo = 'OBJETO_LAMPARA_PIE'
           AND EXISTS (
               SELECT 1
               FROM usuario_equipado iz
               JOIN usuario_producto upi ON upi.usuario_producto_id = iz.usuario_producto_id
               JOIN producto pi ON pi.producto_id = upi.producto_id
               WHERE iz.usuario_id = ue.usuario_id
                 AND iz.categoria = 'Izquierda'
                 AND pi.codigo <> 'OBJETO_BONSAI'))
       OR (ue.categoria = 'Izquierda'
           AND p.codigo = 'OBJETO_BONSAI'
           AND EXISTS (
               SELECT 1
               FROM usuario_equipado de
               JOIN usuario_producto upd ON upd.usuario_producto_id = de.usuario_producto_id
               JOIN producto pd ON pd.producto_id = upd.producto_id
               WHERE de.usuario_id = ue.usuario_id
                 AND de.categoria = 'Derecha'
                 AND pd.codigo IN ('OBJETO_PILA_LIBROS', 'OBJETO_FAROLILLO')))
);

-- 2. Se borra su fila de usuario_equipado (la misma condición: las filas
--    siguen ahí).
DELETE FROM usuario_equipado
WHERE usuario_producto_id IN (
    SELECT ue.usuario_producto_id
    FROM usuario_equipado ue
    JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE (ue.categoria = 'Derecha'
           AND p.codigo = 'OBJETO_LAMPARA_PIE'
           AND EXISTS (
               SELECT 1
               FROM usuario_equipado iz
               JOIN usuario_producto upi ON upi.usuario_producto_id = iz.usuario_producto_id
               JOIN producto pi ON pi.producto_id = upi.producto_id
               WHERE iz.usuario_id = ue.usuario_id
                 AND iz.categoria = 'Izquierda'
                 AND pi.codigo <> 'OBJETO_BONSAI'))
       OR (ue.categoria = 'Izquierda'
           AND p.codigo = 'OBJETO_BONSAI'
           AND EXISTS (
               SELECT 1
               FROM usuario_equipado de
               JOIN usuario_producto upd ON upd.usuario_producto_id = de.usuario_producto_id
               JOIN producto pd ON pd.producto_id = upd.producto_id
               WHERE de.usuario_id = ue.usuario_id
                 AND de.categoria = 'Derecha'
                 AND pd.codigo IN ('OBJETO_PILA_LIBROS', 'OBJETO_FAROLILLO')))
);

-- 3. Lo que queda puesto pasa a su sitio nuevo. El orden importa por la clave
--    primaria (usuario_id, categoria): primero el bonsái deja Izquierda, y solo
--    después la lámpara puede entrar en ella. Rincon está vacío hasta aquí.
UPDATE usuario_equipado
SET categoria = 'Rincon'
WHERE categoria = 'Izquierda'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo = 'OBJETO_BONSAI'
);

UPDATE usuario_equipado
SET categoria = 'Rincon'
WHERE categoria = 'Derecha'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo IN ('OBJETO_PILA_LIBROS', 'OBJETO_FAROLILLO')
);

UPDATE usuario_equipado
SET categoria = 'Izquierda'
WHERE categoria = 'Derecha'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo = 'OBJETO_LAMPARA_PIE'
);

-- 4. Los productos.
UPDATE producto
SET categoria = 'Izquierda'
WHERE codigo = 'OBJETO_LAMPARA_PIE';

UPDATE producto
SET categoria = 'Rincon'
WHERE codigo IN ('OBJETO_BONSAI', 'OBJETO_PILA_LIBROS', 'OBJETO_FAROLILLO');
