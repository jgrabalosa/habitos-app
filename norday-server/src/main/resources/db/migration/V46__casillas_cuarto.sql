-- Las casillas del cuarto de Nori, T-111d (2-dic-2026).
--
-- La casa de Nori pasa a ser un cuarto con casillas (decidido por Quim el
-- 2-dic). Los sitios viejos (Suelo, Izquierda, Rincon, Arriba) y los fondos
-- (categoría Fondo) desaparecen. Las casillas nuevas se escriben en minúscula,
-- igual que en assets/cuarto/casillas_nori_v1.json del core: alfombra, planta
-- y lampara_leer (hoy son las que tienen productos). El sitio de un objeto es
-- producto.categoria, y lo puesto vive en usuario_equipado (V29, clave
-- primaria usuario_id + categoria). El initializer solo crea lo que no existe:
-- no cambia la categoría de un producto ya sembrado, por eso esta migración.
-- Tampoco se toca producto.activo aquí: la retirada de los cinco objetos y los
-- dos fondos que se quedan sin casilla la hace el initializer al arrancar.
--
-- Se puede ejecutar dos veces: cada paso mira lo que queda por mover (por la
-- categoría vieja de la fila de usuario_equipado), y a la segunda no queda nada.
--
-- Nadie pierde ningún objeto: usuario_producto solo cambia en equipado.

-- 1. Choque en planta: monstera, girasol y bonsái comparten la casilla planta.
--    Quien tiene puesta una planta en Izquierda y el bonsái en Rincon se queda
--    con la de Izquierda, y el bonsái pasa a no puesto. Primero se marca,
--    mientras su fila de usuario_equipado sigue ahí para poder reconocerlo.
UPDATE usuario_producto
SET equipado = FALSE
WHERE usuario_producto_id IN (
    SELECT ue.usuario_producto_id
    FROM usuario_equipado ue
    JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE ue.categoria = 'Rincon'
      AND p.codigo = 'OBJETO_BONSAI'
      AND EXISTS (
          SELECT 1
          FROM usuario_equipado iz
          JOIN usuario_producto upi ON upi.usuario_producto_id = iz.usuario_producto_id
          JOIN producto pi ON pi.producto_id = upi.producto_id
          WHERE iz.usuario_id = ue.usuario_id
            AND iz.categoria = 'Izquierda'
            AND pi.codigo IN ('OBJETO_MONSTERA', 'OBJETO_GIRASOL'))
);

-- 2. Se borra su fila de usuario_equipado (la misma condición: la fila sigue ahí).
DELETE FROM usuario_equipado
WHERE usuario_producto_id IN (
    SELECT ue.usuario_producto_id
    FROM usuario_equipado ue
    JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE ue.categoria = 'Rincon'
      AND p.codigo = 'OBJETO_BONSAI'
      AND EXISTS (
          SELECT 1
          FROM usuario_equipado iz
          JOIN usuario_producto upi ON upi.usuario_producto_id = iz.usuario_producto_id
          JOIN producto pi ON pi.producto_id = upi.producto_id
          WHERE iz.usuario_id = ue.usuario_id
            AND iz.categoria = 'Izquierda'
            AND pi.codigo IN ('OBJETO_MONSTERA', 'OBJETO_GIRASOL'))
);

-- 3. Lo que se queda sin casilla deja de estar puesto: todo lo puesto en Arriba
--    y en Fondo, en Suelo el cojín, y en Rincon los libros y el farolillo.
--    Otra vez primero se marca y luego se borra.
UPDATE usuario_producto
SET equipado = FALSE
WHERE usuario_producto_id IN (
    SELECT ue.usuario_producto_id
    FROM usuario_equipado ue
    JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE ue.categoria IN ('Arriba', 'Fondo')
       OR (ue.categoria = 'Suelo' AND p.codigo = 'OBJETO_COJIN_GRANDE')
       OR (ue.categoria = 'Rincon' AND p.codigo IN ('OBJETO_PILA_LIBROS', 'OBJETO_FAROLILLO'))
);

-- 4. Se borran sus filas de usuario_equipado (la misma condición).
DELETE FROM usuario_equipado
WHERE usuario_producto_id IN (
    SELECT ue.usuario_producto_id
    FROM usuario_equipado ue
    JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE ue.categoria IN ('Arriba', 'Fondo')
       OR (ue.categoria = 'Suelo' AND p.codigo = 'OBJETO_COJIN_GRANDE')
       OR (ue.categoria = 'Rincon' AND p.codigo IN ('OBJETO_PILA_LIBROS', 'OBJETO_FAROLILLO'))
);

-- 5. Lo que queda puesto pasa a su casilla nueva. Con los pasos de arriba no
--    hay choque en la clave primaria (usuario_id, categoria): cada casilla
--    nueva recibe como mucho una fila por usuario.
--      Suelo     -> alfombra     (la alfombra redonda y la estera)
--      Izquierda -> planta       (monstera y girasol)
--      Izquierda -> lampara_leer (la lámpara de pie)
--      Rincon    -> planta       (el bonsái)
UPDATE usuario_equipado
SET categoria = 'alfombra'
WHERE categoria = 'Suelo'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo IN ('OBJETO_ALFOMBRA_REDONDA', 'OBJETO_ESTERA_HOJAS')
);

UPDATE usuario_equipado
SET categoria = 'planta'
WHERE categoria = 'Izquierda'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo IN ('OBJETO_MONSTERA', 'OBJETO_GIRASOL')
);

UPDATE usuario_equipado
SET categoria = 'lampara_leer'
WHERE categoria = 'Izquierda'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo = 'OBJETO_LAMPARA_PIE'
);

UPDATE usuario_equipado
SET categoria = 'planta'
WHERE categoria = 'Rincon'
  AND usuario_producto_id IN (
    SELECT up.usuario_producto_id
    FROM usuario_producto up
    JOIN producto p ON p.producto_id = up.producto_id
    WHERE p.codigo = 'OBJETO_BONSAI'
);

-- 6. Los productos. Los cinco retirados (cojín, libros, farolillo, banderines,
--    luces) y los dos fondos conservan su categoría vieja: no se venden, y
--    quien los tiene los sigue teniendo.
UPDATE producto
SET categoria = 'alfombra'
WHERE codigo IN ('OBJETO_ALFOMBRA_REDONDA', 'OBJETO_ESTERA_HOJAS');

UPDATE producto
SET categoria = 'planta'
WHERE codigo IN ('OBJETO_MONSTERA', 'OBJETO_GIRASOL', 'OBJETO_BONSAI');

UPDATE producto
SET categoria = 'lampara_leer'
WHERE codigo = 'OBJETO_LAMPARA_PIE';
