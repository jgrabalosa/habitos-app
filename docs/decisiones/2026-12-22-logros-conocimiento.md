# Los logros de Norday Conocimiento premian recordar

_22-dic-2026. Decidido por Quim ese mismo día._

## Contexto

Había nueve logros sueltos (900 monedas): los de llegada, tres rachas y cuatro de cantidad. Ninguno
premiaba acordarse días después, que es para lo que sirve la app, y «Nivel completo» saltaba con la
primera lectura si el nivel tenía una sola píldora.

## Decisión

1. **26 logros, 2600 monedas**, las mismas que reparten los de Focus. Los nueve de antes conservan
   código, puntos, categoría y nivel; cambian un nombre («A la primera» → «Primer acierto») y las
   descripciones.
2. **Seis series con medalla**; la de memoria («recordados tras 7 días sin verlos») es la primera y
   su oro paga 250. Las de cantidad (píldoras, aciertos, rutas) no pasan de 100 por escalón.
3. **Nada castiga ni se cierra.** Fallar un reto solo retrasa que cuente como recordado; hay un logro
   por acertar lo que se falló y otro por volver tras unos días. Los días distintos no piden seguidos.
4. **Todo cabe en el contenido de salida**, y ningún logro pide leerlo todo.
5. **Mínimos: 3 píldoras por nivel y 5 por ruta** para contar como completos. El 3 es el del candado.

## Alternativas descartadas

- **Mínimo de 2 por nivel**: dos lecturas del primer día darían 100 monedas.
- **Aciertos seguidos o semana sin fallos**: castigan fallar, y fallar es parte del repaso.
- **Diamantes ahora**: con el contenido de salida saldrían baratos. Se añaden cuando crezca el contenido.
- **Premiar guardar, valorar o compartir**: no es aprender, y sesga las valoraciones.
- **Guardar contadores en una tabla**: todo sale de las lecturas y las respuestas; sin migración.

## Consecuencias

- Las series salen con su medalla cuando la app use un core que sepa sus nombres; con `v0.73.0` se
  ven sueltas en «Por conseguir».
- Si el contenido sale con rutas de menos de 5 píldoras o niveles de menos de 3, esos logros no se dan
  en ellas: hay que mirarlo antes de cargarlo.

## Después (23-dic-2026)

- El core `v0.74.0` ya sabe los nombres de las seis series.
- Con los retos apagados (T-367), los diez logros que los piden están inactivos.
- El candado va por proporción, no por un 3 fijo (T-368); el mínimo de estos logros sigue en 3.
- Aparte de estos 26, cada medalla de un subtema es un logro, con diamante (T-387). Cómo van, en
  `docs/funcionamiento/conocimiento.md`.
