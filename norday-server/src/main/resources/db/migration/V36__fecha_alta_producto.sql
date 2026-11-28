-- Fecha de alta del producto (T-106): la tienda enseñará «novedades» y hoy solo
-- se sabe qué es nuevo por la fecha de una oferta; identidades, fondos y objetos
-- no tienen oferta. Novedad = dado de alta hace 30 días o menos (lo calcula el core).
--
-- NULL significa «de antes de que existiera el campo» y nunca cuenta como
-- novedad. No se rellena nada de lo que ya existe: los productos nuevos la
-- llevan sola al crearse (@PrePersist, fecha UTC).
ALTER TABLE producto ADD COLUMN IF NOT EXISTS fecha_alta DATE;
