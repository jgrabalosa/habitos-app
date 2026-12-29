-- Seguridad de la cuenta (auditoría del 24-dic-2026).
--
-- usuario.version_sesion: la tanda de las sesiones que valen. Cada token lleva
-- la suya; al subirla (contraseña nueva, o una cuenta de correo que pasa a
-- Google) dejan de valer todos los de antes. Un token de antes de la V55 no la
-- lleva y cuenta como 0: nadie se queda fuera al desplegar.
--
-- codigo_recuperacion.intentos: cuántas veces se ha probado ese código. A la
-- quinta deja de valer.
--
-- Las dos con valor por defecto: el jar anterior sigue guardando sin ellas.
-- Se puede ejecutar dos veces.
ALTER TABLE usuario ADD COLUMN IF NOT EXISTS version_sesion INTEGER NOT NULL DEFAULT 0;
ALTER TABLE codigo_recuperacion ADD COLUMN IF NOT EXISTS intentos INTEGER NOT NULL DEFAULT 0;
