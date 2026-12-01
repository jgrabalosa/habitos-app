-- El recetario de Nori (T-108a): qué comidas ha probado cada usuario, cuándo fue
-- la primera vez y cuántas veces se la ha comido. Hasta ahora solo se guardaba
-- cuántas comidas hoy (mascota.comidas_dia) y el día de la última.
CREATE TABLE IF NOT EXISTS comida_probada (
    usuario_id  INTEGER NOT NULL,
    producto_id INTEGER NOT NULL,
    primera_vez TIMESTAMP WITH TIME ZONE NOT NULL,
    veces       INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (usuario_id, producto_id),
    CONSTRAINT FK_comidaprobada_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (usuario_id),
    CONSTRAINT FK_comidaprobada_producto FOREIGN KEY (producto_id) REFERENCES producto (producto_id)
);

-- Las bayas del bosque, ya probadas por quien alimentó alguna vez a Nori: antes
-- de la versión grande era la única comida que existía. primera_vez es el día de
-- su última comida (al principio del día, en UTC) y veces = 1.
INSERT INTO comida_probada (usuario_id, producto_id, primera_vez, veces)
SELECT m.usuario_id, p.producto_id,
       CAST(m.fecha_ultima_comida AS TIMESTAMP) AT TIME ZONE 'UTC', 1
FROM mascota m
JOIN producto p ON p.codigo = 'COMIDA_BASICA'
WHERE m.fecha_ultima_comida IS NOT NULL
ON CONFLICT (usuario_id, producto_id) DO NOTHING;
