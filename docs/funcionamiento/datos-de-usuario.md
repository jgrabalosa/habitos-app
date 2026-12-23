# Datos del usuario: borrado de cuenta y exportación

Movido desde `CLAUDE.md` (T-005a).

## Borrado de cuenta: patrón LimpiadorDatosUsuario

`UsuarioService.eliminarCuenta()` **no** conoce las tablas de cada módulo.
Declara la interfaz `LimpiadorDatosUsuario` (en `core.service`), Spring
recolecta todas sus implementaciones en un `List<LimpiadorDatosUsuario>`,
se recorren, y solo después se borra el `Usuario`.

Implementaciones actuales, siete:

- `LimpiadorHabitos` — primero el registro de avisos de la app (`aviso_app`,
  que solo cuelga del usuario); luego, por cada hábito, el libro de hitos (`hito_pagado`),
  las reversiones, los registros, los ritmos y el historial de
  objetivos (`habito_objetivo`); luego los hábitos; luego las categorías
  propias. El libro de hitos va antes que los registros porque también
  apunta a ellos.
- `LimpiadorGamificacion` — el recetario (`comida_probada`, apunta a usuario y
  producto), logros, monedas, lo puesto (`usuario_equipado`)
  antes que los productos (apunta a ellos), productos, mascota.
- `LimpiadorRecuperacion` — códigos de recuperación de contraseña, que
  cuelgan del email y no del id.
- `LimpiadorConocimiento` — píldoras vistas, preferencias de categoría,
  valoraciones y, desde V40, lecturas, repasos y respuestas a los retos; desde
  V52, el aviso diario (`aviso_conocimiento`); desde V54, lo de cada subtema
  (`usuario_temario`).
- `LimpiadorDispositivos` — los tokens de notificaciones de todas las apps
  (`usuario_dispositivo`).
- `LimpiadorEnfoque` — las sesiones de Norday Focus (`sesion_enfoque`). Los
  minutos que llevaron a un hábito son registros del hábito y los borra
  `LimpiadorHabitos`.
- `LimpiadorCategorias` (motor, D-122) — las categorías propias, también las
  archivadas. Antes de borrar cada una avisa a las apps
  (`OyenteCategorias.alBorrar`): Habits deja sus hábitos sin categoría y
  Focus suelta sus sesiones, así que el orden entre limpiadores sigue dando
  igual.
- `LimpiadorUsoApp` — las apps que usa el usuario (`usuario_app`, V47).

**Cada módulo nuevo que guarde datos colgando de `Usuario` debe aportar su
propio limpiador.** Esto sustituye a la regla frágil de "acordarse de
añadir cada tabla nueva a `eliminarCuenta`": ese método ya no se toca.
El orden entre limpiadores es indiferente (son árboles de FK
independientes que solo apuntan a `Usuario`); el orden *dentro* de cada
limpiador sí importa.

Las cuentas de invitado abandonadas se borran solas a los 90 días sin abrirse
(`LimpiezaInvitadosScheduler`, con este mismo `eliminarCuenta`).

## Juntar un invitado con una cuenta: FusionadorDatosUsuario (T-213)

El tercer contrato del mismo patrón: `FusionadorDatosUsuario` (en
`core.service`), uno por módulo (`FusionadorHabitos`, `FusionadorGamificacion`,
`FusionadorConocimiento`, `FusionadorDispositivos`, `FusionadorEnfoque` y
`FusionadorUsoApp`), que `UsuarioService.juntarInvitado` recorre antes de borrar
al invitado. **Un módulo nuevo que guarde datos colgando de `Usuario` aporta
su limpiador, su exportador y su fusionador** (`JuntarInvitadoTest` falla si
falta el fusionador). Las reglas, en `cuenta-invitado.md`, «Juntar».

## Las apps que usa cada usuario (`usuario_app`, V47)

Tabla del motor (`core`): una fila por usuario y app (`habitos`,
`conocimiento`, `enfoque`, la lista cerrada de `AppNorday`). Guarda `app`,
`primer_uso` y `ultimo_uso`, que son días (UTC), y nada más. La clave primaria
es (`usuario_id`, `app`) y la clave ajena a `usuario` no lleva `ON DELETE
CASCADE`: la cuenta se borra con `LimpiadorUsoApp`, como las demás tablas.

**Cuándo se anota.** `JwtFilter`, justo después de anotar el último acceso,
llama a `UsoAppService.anotar(usuarioId, AppNorday.deCabecera(X-Norday-App))`.
Sin cabecera cuenta como `habitos` (la APK ya instalada); una cabecera
desconocida da `null` y no anota nada. Se escribe como mucho una vez al día por
usuario y app (mapa en memoria, como `UltimoAccesoService`; un reinicio cuesta
a lo sumo una escritura más): `INSERT … ON CONFLICT (usuario_id, app) DO UPDATE`
que sube `ultimo_uso` y nunca toca `primer_uso`. **Nunca rompe la petición**:
si la base falla, deja un `warn` y la siguiente petición lo reintenta; sin
esperas.

**Relleno de la V47.** `habitos` para todos los usuarios (alta, y último acceso
o alta); `enfoque` para quien tenga sesiones (`MIN`/`MAX` de `dia`) y
`conocimiento` para quien tenga lecturas. Se puede ejecutar dos veces
(`ON CONFLICT DO NOTHING`).

**Lectura.** `GET /api/usuarios/{id}/apps` (solo el propio usuario, 403 si no)
→ `[{"app", "primerUso", "ultimoUso"}]`, por `primer_uso`.

La V47 añade además `logro.serie`, `escalon` y `medalla` (de las series de
medallas), vacías hasta T-121b.

## «¿Cómo nos conociste?» (`respuesta_como_conocio`, V51): no es un dato del usuario

D-132 (19-dic-2026). La pregunta de un toque al final de la bienvenida de
Norday Habits y de Norday Focus. `POST /api/como-nos-conociste` (con token,
como todo `/api`; también el invitado) con `{"opcion": "INSTAGRAM"}` y la
cabecera `X-Norday-App`: 204; una opción que no está en `OpcionComoConocio` o
una app desconocida, 400. Las opciones: `INSTAGRAM`, `TIKTOK`, `YOUTUBE`,
`THREADS`, `PINTEREST`, `LINKEDIN`, `GOOGLE_PLAY`, `RECOMENDACION`, `OTRO` y
`SALTADO` («Saltar»); la V51 lleva la misma lista en su `CHECK`.

**Se guarda suelta, sin el usuario:** solo la opción, la app y la fecha (UTC).
Por eso no tiene limpiador, exportador ni fusionador (no es de nadie, no se
borra con la cuenta y no se pierde al juntar un invitado), y por eso el
servidor no puede impedir que alguien conteste dos veces: eso lo lleva la
marca de la app en el móvil. **La vista semanal para marketing** va con las
demás del esquema `marketing`, en el servidor, no en Flyway (la base de los
tests la hace Hibernate).

## Exportación de datos: el mismo patrón

`ExportacionDatosService.exportar(id)` tampoco conoce las tablas de cada
módulo. La interfaz `ExportadorDatosUsuario` vive en `core.service` y
Spring recolecta sus implementaciones igual que con los limpiadores:
`ExportadorGamificacion`, `ExportadorHabitos`, `ExportadorConocimiento`,
`ExportadorHabitos` (incluye `avisosApp`, el registro de avisos enviados),
`ExportadorDispositivos` (en qué apps hay token y desde cuándo; nunca el
token, como tampoco sale `usuario.fcm_token`) y `ExportadorEnfoque` (sección
`enfoque`: las sesiones, sin la clave y con el nombre de su categoría, su modo,
su valoración y su nota). Las categorías propias, también las archivadas,
salen en `ExportadorHabitos` (`categoriasPropias`, con `archivada`).

`ExportadorUsoApp` (sección `usoApps`: de cada app, `app`, `primerUso` y
`ultimoUso`).

Lo consume `GET /api/usuarios/{id}/exportar`, que comprueba que el
autenticado es el dueño y devuelve el JSON con `Content-Disposition`. Es la
portabilidad del RGPD (art. 20) y está prometida en la política de
privacidad.

**Un módulo nuevo que guarde datos del usuario aporta dos cosas: su
limpiador y su exportador.** Si solo aporta el limpiador, la exportación
mentirá por omisión.
