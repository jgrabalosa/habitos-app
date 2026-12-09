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
-- Las cuatro columnas de la racha en reversion_registro (racha_actual_previa,
-- racha_maxima_previa, periodo_meta_alcanzada_previo, ultima_fecha_previa) NO
-- se tocan aquí: van siempre a null y no estorban.

DROP TABLE IF EXISTS racha;
DROP SEQUENCE IF EXISTS racha_racha_id_seq;
