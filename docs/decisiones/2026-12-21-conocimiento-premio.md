# Norday Conocimiento paga una vez por píldora

_21-dic-2026. Diseño del premio de Norday Conocimiento (T-317), con la forma
del de Norday Focus._

## Contexto

Terminar una píldora y contestar su reto tiene que valer algo, como una sesión
de Focus o un día de hábito, sin convertir la lectura en una fuente de monedas:
la economía es una sola para todo el ecosistema.

## Decisión

1. **Una lectura paga 5 monedas y 1 XP, solo la primera vez que se lee esa
   píldora.** Releer es bueno (repasar), pero no paga: se guarda, cuenta para la
   racha y no programa retos nuevos.
2. **Una respuesta paga 2 monedas; acertar añade 3 monedas y 1 XP.** Contestar
   cuenta aunque se falle: lo que se premia es el esfuerzo, no solo el acierto.
3. **Tope diario común de 60 monedas y 12 XP**, sumando lecturas y respuestas.
   Con el tope de monedas alcanzado no se paga nada más ese día, tampoco XP. El
   día es el de la lectura (la app puede mandarla después, sin conexión), no el
   del envío.
4. **El premio se guarda en la fila** de la lectura o de la respuesta y un
   reintento con la misma clave devuelve ese premio sin pagar otra vez.

## Alternativas descartadas

- **Pagar cada lectura**: releer para ganar monedas. Se paga leer por primera
  vez, no volver a leer.
- **Dos topes sueltos** (uno de lecturas y otro de respuestas): el mismo
  argumento que en Focus. Un solo contador es «lo que paga Conocimiento hoy».
- **Pagar solo el acierto**: castiga intentarlo, y el reto inmediato es la
  mitad de «hecha».

## Consecuencias

- Tres lecturas y dos aciertos dan 25 monedas y 5 XP, lo mismo que un día de
  hábito. Usar Conocimiento a diario rinde como mantener un hábito, sin pasarse.
- El tope de 60 se alcanza con unas doce píldoras y sus retos: más allá, el día
  sigue contando para la racha pero no paga.
- Las cifras viven en `ParametrosConocimiento` y el contrato en
  `docs/funcionamiento/conocimiento.md` («Terminar una lectura»).
