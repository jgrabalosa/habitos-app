# Norday Focus: el puerto DestinoMinutos

Movido desde `CLAUDE.md` (T-005a).

Una sesión de Norday Focus puede llevar sus minutos a un hábito de minutos.
`enfoque` no conoce los hábitos ni `habitos` conoce las sesiones: el motor
declara el puerto `DestinoMinutos` (`gamificacion.service`, con los records
`DestinoDisponible`, `ResultadoAporte` y `ProgresoDestino` en
`gamificacion.model`) y `habitos`
lo implementa en `DestinoMinutosHabitos` (tipo `habito`). `enfoque` recibe
todos los destinos como `List<DestinoMinutos>` y elige por `tipo()`.

- **El destino nunca lanza por sus reglas.** `DestinoMinutosHabitos.aportar`
  valida antes de completar (dueño, que exista, que no esté en pausa, que el
  día sea de minutos en la versión vigente ese día, semana en curso, no
  futuro y no anterior al alta del hábito, de 1 a 600) y responde `RECHAZADO` con un código de motivo, que es
  una clave de `mensajes/habitos`. Si completar lanza igualmente una
  `ConflictoException` (una carrera), se traduce a `RECHAZADO`. Un fallo
  técnico, o un `IllegalArgumentException` inesperado, sí sale: la sesión
  queda `PENDIENTE`, `EnfoqueController` responde 503 y la app reintenta con
  la misma clave (5xx o sin respuesta = reintentar; 400 y 409 = definitivo).
  Una espera de bloqueo agotada también es 503, con el texto del resto de la
  API (`error.bloqueo.reintentar`): el manejador de `EnfoqueController` va
  antes que el global para todo `DataAccessException` y lo distingue. Si la
  cuenta se borra mientras el alta espera el bloqueo del usuario, 404.
- **Registrar una sesión son tres transacciones, no una**
  (`SesionEnfoqueService.registrar`, sin `@Transactional`): guardar la sesión
  (idempotente por clave, aporte `PENDIENTE` si hay destino), aportar en la
  transacción propia del destino, apuntar el resultado. Es la lección de
  `asegurarIdentidad`: con una transacción compartida, la excepción de
  completar la marcaría para deshacer y la sesión se perdería con
  `UnexpectedRollbackException`. Hay un test que lo demuestra
  (`SesionEnfoqueTest.rechazoDentroDeCompletar_noSeLlevaPorDelanteLaSesion`).
- **El adaptador corre en `REQUIRES_NEW` y captura fuera de la plantilla.**
  Capturar dentro no sirve: completar ya habría marcado la transacción.
  Sin transacción exterior, `REQUIRES_NEW` no pide una segunda conexión.
- **Quien llama a `aportar` no puede tener una transacción abierta.**
  Completar bloquea al usuario en su transacción, con otra conexión; si la
  de fuera ya lo tuviera bloqueado (el alta de la sesión lo bloquea), las
  dos se esperarían hasta agotar el tope, y Postgres no lo ve como abrazo
  (son dos conexiones del mismo hilo). `DestinoMinutosHabitos.aportar`
  lanza `IllegalStateException` si al entrar hay una transacción activa.
- **La clave de la sesión es la clave del registro.** Un reintento no suma
  ni paga dos veces, ni en `sesion_enfoque` ni en `registro`; una sesión que
  quedó `PENDIENTE` (el proceso murió entre aportar y apuntar) se completa
  al reintentar, con `REPETIDO`.
- **El reintento devuelve el resultado original.** La sesión guarda lo que
  pagó el hábito (`monedas_aportadas`, `xp_aportada`, `logros_aportados`) y
  el 200 lo devuelve; el progreso del día se lee en el momento con
  `DestinoMinutos.progreso`, que solo lee. Nunca se vuelve a llamar a
  `aportar` para una sesión cerrada.
- **El resultado se apunta con precedencia** (en el propio `UPDATE`):
  `PENDIENTE` lo acepta todo, `ACEPTADO` gana a `REPETIDO` y `RECHAZADO`,
  `REPETIDO` gana a `RECHAZADO`.
- **Limitación conocida:** deshacer en Norday Habits un registro que vino de
  una sesión no toca la sesión (sus `minutos_aportados` se quedan), y si la
  sesión estaba `PENDIENTE`, un reintento posterior volvería a sumar.
- **Enfoque paga lo suyo, aparte del hábito** (desde el 16-nov-2026,
  `docs/decisiones/2026-11-16-focus-paga-lo-suyo.md`): cada sesión que cuenta
  paga monedas y XP (`PremioEnfoqueService`, cifras en
  `ParametrosPremioEnfoque`, tope de 120 monedas al día) y los logros de
  Focus (`LogrosEnfoqueService`), tenga hábito o no. **Se paga en el paso 1**,
  dentro de la transacción del alta y con el usuario ya bloqueado, y se guarda
  en la sesión (`premio_*`, V27): el reintento devuelve el guardado. Si lleva
  hábito, el hábito paga además lo suyo, con sus reglas, igual que el panel
  de minutos, y la respuesta lo separa: `aporte` (hábito) y `premio` (sesión).
- **El ánimo de Nori junta las apps** (`CumplimientoCombinado`, motor): cada
  app implementa `CumplimientoDiarioPort` con `enUso`, y solo cuentan las que
  el usuario usa. Focus está en uso con sesiones en 3 días distintos de los
  últimos 14; con menos, es `usoReciente`, que solo cuenta si no hay ninguna
  app en uso (12-dic-2026). Con una sola, el ánimo es el suyo, sin cambios. Una app
  nueva que mueva el ánimo aporta su implementación.

## Etiquetas (T-216a, V49)

Sin Norday Habits, una sesión de Focus no se podía clasificar. Cada usuario
tiene sus etiquetas («Estudio», «Trabajo»…) en el servidor (se ven en otro
móvil y entran en exportar, borrar y juntar). Decidido por Quim el 12-dic.

- **Una sesión lleva un hábito o una etiqueta, nunca las dos.**
  `PeticionSesionDTO` gana `etiqueta` (un id, opcional; la APK que no lo manda
  sigue igual). Con `destino` y `etiqueta` a la vez, 400
  (`enfoque.peticion.destino.etiqueta`). La etiqueta no es un destino: no
  pasa por `DestinoMinutos` y no paga nada aparte.
- **Una etiqueta que no vale no hace perder la sesión.** Si no es del usuario
  o está archivada, la sesión se guarda sin etiqueta y la respuesta lo dice
  (`sesion.etiqueta` = `null`), como un destino que no vale.
- **Idempotencia:** el mismo cuerpo con la misma etiqueta, 200; con otra, 409,
  como cualquier otro campo. Si se guardó sin etiqueta porque la pedida no
  valía, el reintento con esa misma es la misma petición (200). Una etiqueta
  archivada después del alta la sigue llevando la sesión, y el reintento con
  ella también es 200.
- **API** (`EnfoqueController`, el usuario sale del token):
  `GET /api/enfoque/etiquetas` → `{etiquetas:[{id, nombre, color, orden}]}`
  (las no archivadas, por `orden` y `id`); `POST` `{nombre, color}` → 201;
  `PUT /{id}` `{nombre?, color?, orden?}` (un `null` es «sin cambio») → 200;
  `DELETE /{id}` → 204 (archiva). 404 si no es suya o está archivada; 409 si
  el nombre ya existe; 400 si no cumple.
- **Reglas** (`EtiquetaEnfoqueService`, con el usuario bloqueado al escribir):
  nombre de 1 a 24 caracteres sin los espacios de los lados, único entre las
  no archivadas sin distinguir mayúsculas (y el índice único parcial de la
  V49 en la base); `color` de la paleta (`lavanda`, `menta`, `coral`, `sol`,
  `cielo`, `rosa`); como mucho **12 sin archivar**. **Borrar = archivar:** sale
  de la lista, las sesiones la conservan, y el nombre se puede volver a crear.
- **Las sesiones en las respuestas** (alta e historial) llevan
  `etiqueta: {id, nombre, color}` o `null`.
- **El resumen** gana `etiquetas: [{id, nombre, color, minutos, sesiones}]`
  (solo las sesiones que cuentan del rango, también de las archivadas, de más
  a menos minutos y, a igualdad, por id) y `sinEtiqueta: {minutos, sesiones}`
  (con hábito o sin nada).
- **Datos del usuario:** `LimpiadorEnfoque` borra las sesiones y después las
  etiquetas; `ExportadorEnfoque` las exporta (y cada sesión con el nombre de
  la suya); `FusionadorEnfoque` las junta (`cuenta-invitado.md`, «Juntar»).

