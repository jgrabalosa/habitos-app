-- Categorías comunes, el cronómetro y la valoración de Norday Focus (D-122,
-- 16-dic-2026).
--
-- 1. categoria.archivada: borrar una categoría es archivarla. Sale de las
--    listas y no se elige; la fila se queda para lo que la conserve (las
--    sesiones de Focus). Las globales nunca se archivan.
--
-- 2. sesion_enfoque:
--    - categoria_ref: la categoría de la sesión (NULL, sin categoría). Sin
--      ON DELETE: borrar es archivar, y la baja de la cuenta suelta antes lo
--      que la lleve (OyenteCategorias.alBorrar).
--    - modo: CUENTA_ATRAS (lo de siempre) o CRONOMETRO (cuenta hacia arriba
--      hasta que se para; su duración objetivo es el tope, 120).
--    - valoracion (1 a 5) y nota (hasta 500, como la de Norday Habits): cómo
--      fue, si el usuario lo dice al acabar. NULL si no.
--
-- 3. Las etiquetas de Focus (V49) pasan a categorías propias, cada una de su
--    usuario, y sus sesiones a ellas:
--    - una sin archivar con el nombre de una global (recortado, sin distinguir
--      mayúsculas) se junta con la global; con el de una propia sin archivar
--      del usuario, con esa;
--    - las demás, también las archivadas, se crean como propias, con su
--      archivada, su orden y el color de su paleta en hexadecimal (el de
--      fondo claro de la app), sin icono. Una de un solo carácter pasa tal
--      cual: el mínimo de 2 solo se pide al crear o editar.
--    El tope de 20 propias no se aplica aquí (solo al crear).
--
-- 4. Las sesiones dedicadas a un hábito toman la categoría del hábito (la
--    que tiene hoy).
--
--    Copiadas, etiqueta_enfoque y sesion_enfoque.etiqueta_ref se borran: sin
--    entidad que las limpie, la baja o el juntar de alguien con etiquetas
--    fallarían por su clave ajena a usuario. Antes de producción, la copia de
--    seguridad de siempre.
--
-- IF NOT EXISTS en lo que crea, y el paso de las etiquetas solo si la tabla
-- sigue ahí, para poder repetirla.

ALTER TABLE categoria
    ADD COLUMN IF NOT EXISTS archivada BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE sesion_enfoque
    ADD COLUMN IF NOT EXISTS categoria_ref INTEGER
        CONSTRAINT FK_sesion_enfoque_categoria REFERENCES categoria(categoria_id);

ALTER TABLE sesion_enfoque
    ADD COLUMN IF NOT EXISTS modo VARCHAR(16) NOT NULL DEFAULT 'CUENTA_ATRAS';

ALTER TABLE sesion_enfoque
    ADD COLUMN IF NOT EXISTS valoracion INTEGER
        CONSTRAINT CK_sesion_enfoque_valoracion CHECK (valoracion BETWEEN 1 AND 5);

ALTER TABLE sesion_enfoque
    ADD COLUMN IF NOT EXISTS nota VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_sesion_enfoque_categoria ON sesion_enfoque (categoria_ref);

-- 3. Las etiquetas, solo si siguen ahí (para poder repetirla).
DO $$
BEGIN
    IF to_regclass('public.etiqueta_enfoque') IS NOT NULL THEN
        -- 3. Las etiquetas. Cada etiqueta apunta su categoría en una columna de
        -- trabajo, para pasar después las sesiones.
        ALTER TABLE etiqueta_enfoque
            ADD COLUMN IF NOT EXISTS categoria_ref INTEGER;

        -- 3a. Con el nombre de una global.
        UPDATE etiqueta_enfoque e
        SET categoria_ref = c.categoria_id
        FROM categoria c
        WHERE e.categoria_ref IS NULL
          AND NOT e.archivada
          AND c.es_global
          AND lower(trim(c.nombre)) = lower(trim(e.nombre));

        -- 3b. Con el de una propia sin archivar del usuario.
        UPDATE etiqueta_enfoque e
        SET categoria_ref = (
            SELECT min(c.categoria_id) FROM categoria c
            WHERE c.creador_id = e.usuario_ref
              AND NOT c.es_global
              AND NOT c.archivada
              AND lower(trim(c.nombre)) = lower(trim(e.nombre)))
        WHERE e.categoria_ref IS NULL
          AND NOT e.archivada
          AND EXISTS (
              SELECT 1 FROM categoria c
              WHERE c.creador_id = e.usuario_ref
                AND NOT c.es_global
                AND NOT c.archivada
                AND lower(trim(c.nombre)) = lower(trim(e.nombre)));

        -- 3c. Las demás, una categoría propia nueva por etiqueta. La etiqueta
        -- (e.id) viaja en la descripción solo mientras se enlazan, y luego se borra.
        INSERT INTO categoria (codigo, nombre, descripcion, color, icono, es_global, orden, creador_id, archivada)
        SELECT NULL, e.nombre, 'etiqueta_enfoque:' || e.id,
               CASE e.color
                   WHEN 'lavanda' THEN '#7B63D0'
                   WHEN 'menta'   THEN '#178F5E'
                   WHEN 'coral'   THEN '#E0533F'
                   WHEN 'sol'     THEN '#A87707'
                   WHEN 'cielo'   THEN '#1E88C8'
                   WHEN 'rosa'    THEN '#D63B84'
                   ELSE '#7B63D0'
               END,
               NULL, FALSE, e.orden, e.usuario_ref, e.archivada
        FROM etiqueta_enfoque e
        WHERE e.categoria_ref IS NULL;

        UPDATE etiqueta_enfoque e
        SET categoria_ref = c.categoria_id
        FROM categoria c
        WHERE e.categoria_ref IS NULL
          AND c.descripcion = 'etiqueta_enfoque:' || e.id;

        UPDATE categoria SET descripcion = NULL WHERE descripcion LIKE 'etiqueta_enfoque:%';

        -- 3d. Las sesiones con etiqueta, a su categoría.
        UPDATE sesion_enfoque s
        SET categoria_ref = e.categoria_ref
        FROM etiqueta_enfoque e
        WHERE s.categoria_ref IS NULL
          AND s.etiqueta_ref = e.id;

        -- 3e. Copiadas: fuera la columna y la tabla.
        ALTER TABLE sesion_enfoque DROP COLUMN IF EXISTS etiqueta_ref;
        DROP TABLE etiqueta_enfoque;
    END IF;
END $$;

-- 4. Las dedicadas a un hábito, a la categoría del hábito.
UPDATE sesion_enfoque s
SET categoria_ref = h.tipo_id
FROM habito h
WHERE s.categoria_ref IS NULL
  AND s.destino_tipo = 'habito'
  AND s.destino_ref = h.habito_id
  AND h.tipo_id IS NOT NULL;
