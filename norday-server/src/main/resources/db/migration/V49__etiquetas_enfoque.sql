-- Las etiquetas propias de Norday Focus, T-216a (12-dic-2026).
--
-- Sin Norday Habits, una sesión de Focus no se podía clasificar. Ahora cada
-- usuario tiene sus etiquetas («Estudio», «Trabajo»…) y una sesión lleva un
-- hábito (destino_tipo y destino_ref) o una etiqueta (etiqueta_ref), nunca
-- las dos (lo comprueba el servicio).
--
-- etiqueta_enfoque: nombre de 1 a 24 caracteres; color, un nombre de la
-- paleta de la app (lavanda, menta, coral, sol, cielo o rosa), que la app
-- pinta con la identidad; orden, la posición en la lista; archivada: borrar es
-- archivar, la etiqueta sale de la lista y las sesiones la conservan. Como
-- mucho 12 sin archivar por usuario (en el servicio). creada_en, en UTC.
--
-- El nombre es único por usuario entre las no archivadas, sin distinguir
-- mayúsculas: índice único parcial sobre (usuario_ref, lower(nombre)). Un
-- nombre archivado se puede volver a crear.
--
-- sesion_enfoque.etiqueta_ref: NULL si la sesión no lleva etiqueta. Sin
-- ON DELETE: las etiquetas no se borran (se archivan), y la baja de la cuenta
-- borra antes las sesiones (LimpiadorEnfoque).
--
-- IF NOT EXISTS en todo, para poder repetirla.

CREATE TABLE IF NOT EXISTS etiqueta_enfoque (
    id          SERIAL PRIMARY KEY,
    usuario_ref INTEGER     NOT NULL,
    nombre      VARCHAR(24) NOT NULL,
    color       VARCHAR(12) NOT NULL,
    orden       INTEGER     NOT NULL DEFAULT 0,
    archivada   BOOLEAN     NOT NULL DEFAULT FALSE,
    creada_en   TIMESTAMP   NOT NULL,
    CONSTRAINT FK_etiqueta_enfoque_usuario
        FOREIGN KEY (usuario_ref) REFERENCES usuario(usuario_id)
);

CREATE INDEX IF NOT EXISTS idx_etiqueta_enfoque_usuario ON etiqueta_enfoque (usuario_ref);

CREATE UNIQUE INDEX IF NOT EXISTS uk_etiqueta_enfoque_nombre_activa
    ON etiqueta_enfoque (usuario_ref, lower(nombre)) WHERE NOT archivada;

ALTER TABLE sesion_enfoque
    ADD COLUMN IF NOT EXISTS etiqueta_ref INTEGER
        CONSTRAINT FK_sesion_enfoque_etiqueta REFERENCES etiqueta_enfoque(id);
