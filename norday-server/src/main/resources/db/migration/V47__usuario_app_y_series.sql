-- T-121a: las apps que usa cada usuario, y las columnas de las series de logros.
--
-- usuario_app: una fila por usuario y app (habitos, conocimiento, enfoque).
-- primer_uso y ultimo_uso son días. Los anota UsoAppService en la primera
-- petición autenticada del día. Sin ON DELETE CASCADE: la cuenta se borra con
-- los limpiadores, como las demás tablas.
--
-- logro.serie, escalon y medalla: de las series de medallas. Quedan vacías
-- hasta que las llene el catálogo (T-121b).
--
-- Se puede ejecutar dos veces: IF NOT EXISTS y ON CONFLICT DO NOTHING.
CREATE TABLE IF NOT EXISTS usuario_app (
    usuario_id  INT         NOT NULL REFERENCES usuario(usuario_id),
    app         VARCHAR(30) NOT NULL,
    primer_uso  DATE        NOT NULL,
    ultimo_uso  DATE        NOT NULL,
    PRIMARY KEY (usuario_id, app)
);

ALTER TABLE logro ADD COLUMN IF NOT EXISTS serie   VARCHAR(30);

ALTER TABLE logro ADD COLUMN IF NOT EXISTS escalon INT;

ALTER TABLE logro ADD COLUMN IF NOT EXISTS medalla VARCHAR(10);

-- Relleno. Todos los usuarios usan habitos desde que se registraron.
INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso)
SELECT usuario_id, 'habitos', fecha_registro::date, COALESCE(ultimo_acceso, fecha_registro)::date
FROM usuario
ON CONFLICT DO NOTHING;

-- Quien tenga sesiones de Focus usa enfoque.
INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso)
SELECT usuario_ref, 'enfoque', MIN(dia), MAX(dia)
FROM sesion_enfoque
GROUP BY usuario_ref
ON CONFLICT DO NOTHING;

-- Quien tenga lecturas usa conocimiento.
INSERT INTO usuario_app (usuario_id, app, primer_uso, ultimo_uso)
SELECT usuario_id, 'conocimiento', MIN(dia), MAX(dia)
FROM lectura_pildora
GROUP BY usuario_id
ON CONFLICT DO NOTHING;
