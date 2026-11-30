-- T-087 · La palabra del motor es «puntos», no «monedas» (D-9). La descripción
-- de ENFOQUE_TOPE decía «monedas» y en la app ya se dice «puntos». Solo cambia
-- el texto; el código y el premio no. El initializer no toca los logros que ya
-- existen, así que sin esta migración las bases ya creadas seguirían con el
-- texto viejo. El WHERE lleva el texto viejo: si alguien lo cambió a mano, no se pisa.
UPDATE logro
   SET descripcion = 'Llega al tope de puntos de las sesiones en un día'
 WHERE codigo = 'ENFOQUE_TOPE'
   AND descripcion = 'Llega al tope de monedas de las sesiones en un día';
