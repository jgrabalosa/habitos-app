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
  últimos 14; con menos, es `usoReciente`: cuenta entera si no hay ninguna
  app en uso (12-dic-2026) y, si la hay, solo puede alegrarla: una sesión hoy
  la pone feliz aunque los hábitos lleven días sin tocar (28-dic-2026). Con una sola, el ánimo es el suyo, sin cambios. Una app
  nueva que mueva el ánimo aporta su implementación.

## Categorías, cronómetro y valoración (V50, D-122)

Desde el 16-dic-2026 Focus clasifica con **las categorías de Norday**, las
mismas de Norday Habits (del motor; ver `categorias.md`), en lugar de sus
etiquetas (T-216a, V49): la V50 las pasó a categorías propias y borró su
tabla. Los endpoints `/api/enfoque/etiquetas` ya no existen.

- **Una sesión lleva un hábito o una categoría, nunca los dos.**
  `PeticionSesionDTO` trae `categoria` (un id, opcional). Con `destino` y
  `categoria` a la vez, 400 (`enfoque.peticion.destino.categoria`). **Con un
  hábito, la sesión toma la categoría del hábito** al guardarla
  (`DestinoMinutos.categoriaDe`, que implementa `DestinoMinutosHabitos`).
- **Una categoría que no vale no hace perder la sesión.** Si no es global ni
  del usuario, o está archivada (`CategoriaService.paraUsuario`), la sesión se
  guarda sin categoría y la respuesta lo dice (`sesion.categoria` = `null`).
- **Idempotencia:** el mismo cuerpo con la misma categoría, 200; con otra, 409.
  Si se guardó sin categoría porque la pedida no valía, el reintento con esa
  misma es la misma petición (200). Una categoría archivada después del alta
  la sigue llevando la sesión, y el reintento con ella también es 200. Con un
  hábito no se compara (la pone el hábito).
- **El cronómetro:** `modo` = `CRONOMETRO` (o `CUENTA_ATRAS`, o nada). Su
  `duracionObjetivoMin` es el tope, 120 (`TOPE_CRONOMETRO_MIN`): se puede no
  mandar; otro valor, 400 (`enfoque.peticion.objetivo.cronometro`). **Pararlo
  con más de diez minutos es completarlo:** una `TERMINADA` se guarda como
  `COMPLETADA` (paga el remate de 5 monedas y cuenta para «cuatro completadas»).
  Un modo que no existe, 400. **Los logros de 60 y 120 minutos y la serie
  `ENFOQUE_SESION` miran los minutos reales del cronómetro**
  (`SesionEnfoque.minutosDeLaSesionLarga`), no su objetivo.
- **La valoración:** `PUT /api/enfoque/sesiones/{clave}/valoracion`
  `{valoracion?, nota?}` → 200 con la sesión. De 1 a 5 y hasta 500 caracteres
  (como Norday Habits); sustituye lo que hubiera y un null lo quita; una nota
  vacía o de espacios es null. 404 si la sesión no es suya; 400 si no cumple.
  No paga ni concede nada.
- **Cambiar la categoría** (D-125, F15; desde Estadísticas):
  `PUT /api/enfoque/sesiones/{clave}/categoria` `{"categoriaId": 12}` o
  `{"categoriaId": null}` («Sin categoría»; aquí el null no es «sin cambio») →
  200 con la sesión. La nueva tiene que valer ahora (`paraUsuario`: global o
  propia sin archivar); si no, 400 (`enfoque.categoria.no.vale`). Sin cuerpo,
  400. 404 si la sesión no es suya; **409 si fue a un hábito**
  (`enfoque.categoria.con.habito`: su categoría es la del hábito). Vale para
  cualquier estado, también `PERDIDA`. No paga ni concede nada; el resumen la
  sigue al momento. **Ojo con la idempotencia:** tras cambiarla, reenviar el
  alta con la categoría de antes da 409 (`enfoque.sesion.clave.otra`); la app
  solo deja cambiar las sesiones que ya vienen del servidor, así que no pasa.
- **Las sesiones en las respuestas** (alta, historial, valorar y cambiar la categoría) llevan
  `categoria: {categoriaId, codigo, nombre, color, icono, esGlobal, archivada}`
  o `null`, `modo`, `valoracion` y `nota`. La app traduce las de serie por
  `codigo`.
- **El historial no lleva las perdidas** (Quim, 18-dic: no suman minutos, monedas
  ni nada), ni en las páginas ni en `total`; siguen en la base (resumen,
  exportación, logros). **Filtro:** `?categoria=<id>` (las de esa categoría) o
  `?categoria=0` (las que no llevan); negativa, 400. La respuesta trae siempre
  `categorias` (las que llevan sus sesiones, por nombre, como en las demás
  respuestas de Focus) y `conSinCategoria`: lo que ofrece el filtro, que no
  cambia con él.
- **El historial lleva lo ganado** (Quim, 18-dic): cada fila, además del
  `aporte` (`estado`, `motivo`, `motivoTexto`, `minutos`) con `monedas`, `xp`
  y `logros` (lo que pagó el hábito), y un `premio` como el del alta
  (`monedas`, `xp`, `logros`, `topeAlcanzado`: lo que pagó la sesión). Los
  logros, como lista de códigos. Sale de lo guardado al registrar
  (`premio_*`, `*_aportad*`): no se recalcula. **Cambiar la categoría responde
  con esa misma fila** (`filaHistorial`): la app la pone en lugar de la de antes.
- **El resumen** trae `categorias: [{categoriaId, codigo, nombre, color, icono,
  esGlobal, archivada, minutos, sesiones}]` (solo las sesiones que cuentan del
  rango, también de las archivadas, de más a menos minutos y, a igualdad, por
  id) y `sinCategoria: {minutos, sesiones}`.
- **Datos del usuario:** `LimpiadorEnfoque` borra las sesiones; las categorías,
  el motor (`LimpiadorCategorias`), que antes avisa (`OyenteCategoriasEnfoque`
  suelta las sesiones). `ExportadorEnfoque` exporta cada sesión con el nombre
  de su categoría, su modo, su valoración y su nota. Al juntar, las categorías
  las pasa el motor (`FusionadorCategorias`) y, si una se funde con la de la
  cuenta, `OyenteCategoriasEnfoque` cambia las sesiones de categoría.
- **Tests:** `CategoriasEnfoqueTest`, `V50MigracionTest` y, para la categoría
  del hábito (sin transacción), `SesionEnfoqueTest`.
