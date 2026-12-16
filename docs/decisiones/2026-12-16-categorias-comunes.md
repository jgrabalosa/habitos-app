# Las categorías, comunes a las apps (D-122, 16-dic-2026)

**Decisión (Quim):** una sola lista de categorías por cuenta para Norday
Habits y Norday Focus. `Categoria` pasa del módulo `habitos` al motor
(`com.norday.core`) con su nombre, y la regla del motor deja de prohibir la
palabra «Categoria». Las etiquetas de Focus (V49) pasan a categorías propias
en la V50.

**Alternativas descartadas:**
- *Dejarla en `habitos` con un puerto del motor que implementa Habits:* la
  regla no cambiaba, pero las categorías de Focus seguirían siendo de Habits
  por dentro, y una tercera app dependería de Habits para clasificar.
- *Al motor con otro nombre («Clasificacion»):* la regla no cambiaba, pero el
  código, la tabla y la pantalla hablarían de cosas distintas.

**Lo que se decidió con ella:**
- Borrar es archivar: sale de las listas; los hábitos pasan a «sin categoría»
  (como hasta ahora) y las sesiones la conservan para el historial.
- Emoji y color, como en Habits; las etiquetas pasan con el color de su paleta
  en hexadecimal y sin emoji. Límites de Habits: 20 propias, de 2 a 30.
- `PRIMERA_CATEGORIA`, venga de la app que venga.
- Quien usa una categoría se entera por `OyenteCategorias`; el motor no sabe
  quién la lleva.
