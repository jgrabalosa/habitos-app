-- T-078 · La comida básica pasa a llamarse «Bayas del bosque» (hay seis comidas
-- y esta es la de bienvenida). Solo cambian el nombre y la descripción; el
-- código y el precio no. El initializer no toca los productos que ya existen,
-- así que sin esta migración las bases ya creadas seguirían con el nombre viejo.
UPDATE producto
   SET nombre = 'Bayas del bosque',
       descripcion = 'Bayas del bosque para Nori: alimentan y dan experiencia'
 WHERE codigo = 'COMIDA_BASICA';
