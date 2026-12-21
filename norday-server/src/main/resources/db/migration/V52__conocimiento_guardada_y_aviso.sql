-- Conocimiento: guardar aparte de leer, y el aviso diario.
--
-- usuario_pildora.guardada: hasta ahora «guardada» era un valor de estado
-- (GUARDADA), así que terminar una lectura (LEIDA) habría borrado que estaba
-- guardada. Pasa a su propia columna. Las GUARDADA de antes quedan VISTA y
-- guardada: el valor GUARDADA ya no existe en EstadoPildora.
--
-- aviso_conocimiento: a qué hora (local del usuario) quiere el aviso de sus
-- retos y si lo quiere. Sin fila = lo de salida: activo, a las 20:00.
-- ultimo_aviso: el día (en su zona) del último, para no mandar dos. Sin ON
-- DELETE CASCADE: la borra LimpiadorConocimiento, como las demás.
--
-- Se puede ejecutar dos veces.
ALTER TABLE usuario_pildora ADD COLUMN IF NOT EXISTS guardada BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE usuario_pildora SET guardada = TRUE, estado = 'VISTA' WHERE estado = 'GUARDADA';

CREATE TABLE IF NOT EXISTS aviso_conocimiento (
    usuario_id   INTEGER PRIMARY KEY,
    activo       BOOLEAN NOT NULL DEFAULT TRUE,
    hora         TIME    NOT NULL DEFAULT '20:00',
    ultimo_aviso DATE,
    CONSTRAINT FK_aviso_conocimiento_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuario (usuario_id)
);
