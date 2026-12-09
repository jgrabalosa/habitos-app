-- Retirar la racha, T-150 (9-dic-2026).
--
-- Norday dejó de contar rachas: el hábito se mide con el ritmo (V16). La
-- tabla racha ya no se escribía al completar desde el 21-oct-2026 y el código
-- que la leía se ha retirado; ninguna app la lee (el detalle del hábito sigue
-- mandando rachaActual y rachaMaxima, siempre a 0, para la APK 1.0.0).
--
-- DROP TABLE se lleva con ella su clave primaria, su UNIQUE de habito_ref, su
-- FK a habito y la secuencia de su identidad (racha_racha_id_seq). Ninguna
-- otra tabla apunta a racha. Sin CASCADE a propósito: si algo inesperado
-- dependiera de ella, la migración falla en vez de llevárselo por delante.
--
-- Se puede ejecutar en una base que ya no tenga la tabla (IF EXISTS), y la
-- secuencia se borra aparte por si quedara suelta en una base antigua.
--
-- Con la tabla se van también las cuatro columnas de la racha que guardaba
-- reversion_registro para deshacer un completado (V9): racha_actual_previa,
-- racha_maxima_previa, periodo_meta_alcanzada_previo y ultima_fecha_previa.
-- Desde T-039 se escribían siempre a null y deshacer no las leía; sin racha
-- no queda nada que restaurar. Los valores que conservan las filas antiguas
-- no los usa nadie, así que se pierden sin efecto. Ningún índice ni
-- restricción las usa. IF EXISTS en cada una, para poder repetirla.

DROP TABLE IF EXISTS racha;
DROP SEQUENCE IF EXISTS racha_racha_id_seq;

ALTER TABLE reversion_registro
    DROP COLUMN IF EXISTS racha_actual_previa,
    DROP COLUMN IF EXISTS racha_maxima_previa,
    DROP COLUMN IF EXISTS periodo_meta_alcanzada_previo,
    DROP COLUMN IF EXISTS ultima_fecha_previa;
