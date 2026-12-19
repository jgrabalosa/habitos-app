-- D-132: «¿Cómo nos conociste?», la pregunta de un toque al final de la
-- bienvenida de Norday Habits y de Norday Focus.
--
-- La respuesta se guarda SUELTA, sin el usuario (lo pidió marketing): solo la
-- opción, la app (de la cabecera X-Norday-App) y la fecha en UTC. Al no ser un
-- dato de la persona, no necesita limpiador, exportador ni fusionador, y no se
-- pierde al juntar un invitado con una cuenta. «Saltar» se guarda como
-- SALTADO, para saber qué parte contesta. Las opciones, las de
-- OpcionComoConocio; la lista del CHECK, la misma.
--
-- La vista semanal para marketing no va aquí: va con las demás del esquema
-- marketing, en el servidor.
--
-- Se puede ejecutar dos veces: IF NOT EXISTS.
CREATE TABLE IF NOT EXISTS respuesta_como_conocio (
    id      BIGSERIAL   PRIMARY KEY,
    opcion  VARCHAR(20) NOT NULL
            CHECK (opcion IN ('INSTAGRAM', 'TIKTOK', 'YOUTUBE', 'THREADS', 'PINTEREST',
                              'LINKEDIN', 'GOOGLE_PLAY', 'RECOMENDACION', 'OTRO', 'SALTADO')),
    app     VARCHAR(30) NOT NULL,
    fecha   TIMESTAMP   NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_respuesta_como_conocio_fecha ON respuesta_como_conocio (fecha);
