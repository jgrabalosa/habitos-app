# Logros comunes: el catálogo entero, a quien lo pida (T-087)

## Contexto

Cada logro tiene `origenApp` (`null` = compartido, `"habitos"`, `"enfoque"`), y el
catálogo de `GET /api/gamificacion/logros/catalogo` se filtra por la cabecera
`X-Norday-App`. Así cada app solo ve los suyos y los compartidos. El core nuevo
quiere mostrar también los logros de las demás apps, para que el usuario vea
qué le queda por conseguir en todo el ecosistema.

## Decisión

Un parámetro de consulta, `?todos=true`, que devuelve el catálogo entero de
logros activos, de cualquier app, con su `origenApp` en el JSON. Sin el
parámetro, todo igual que antes. Con él, la cabecera se ignora.

## Alternativas descartadas

- **Una cabecera nueva (p. ej. `X-Norday-Alcance: todos`).** Las apps ya
  instaladas no la conocen, así que no hay forma de distinguir «este cliente
  quiere todo» de «este cliente no lo pidió». Un parámetro se ve en la URL y
  no depende de que el cliente lo sepa mandar.
- **Un endpoint aparte (`/logros/catalogo/todos`).** Duplica la ruta sin
  necesidad: es el mismo recurso con otro alcance.
- **Quitar el filtro por app del catálogo normal.** Cambiaría lo que ve la app
  instalada (test cerrado incluido) sin que nadie lo pidiera.

## Consecuencias

- Las apps ya instaladas no cambian: no mandan `todos` y reciben lo de siempre.
- Lo pedirá el core nuevo (T-088).
- Los logros de Norday Focus siguen mostrando su texto por código en la app;
  el backend solo añade `origenApp` al JSON, que ya salía.
- La migración V42 corrige el texto de `ENFOQUE_TOPE` («monedas» → «puntos»,
  decisión D-9), sin tocar el premio ni el código del logro.
