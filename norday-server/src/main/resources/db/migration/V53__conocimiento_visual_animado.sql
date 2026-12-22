-- Conocimiento: una animación opcional por tarjeta (el JSON de Lottie, tal
-- cual), siempre junto a su dibujo fijo (visual_svg), que es lo que se ve con
-- «reducir movimiento» o si la animación falla.
--
-- El tipo de tarjeta PREGUNTA no necesita nada aquí: tipo es VARCHAR(20) sin
-- CHECK (V39).
--
-- Se puede ejecutar dos veces.
ALTER TABLE pildora_tarjeta ADD COLUMN IF NOT EXISTS visual_animado TEXT;
