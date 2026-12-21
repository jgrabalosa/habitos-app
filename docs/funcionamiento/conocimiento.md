# Norday Conocimiento: los cimientos (T-316, V52)

Una página que las tarjetas siguientes (T-317 a T-320) irán ampliando.

## Los números, en un sitio

`ParametrosConocimiento` (`conocimiento/.../model/`): el freno de la bandeja
(`LIMITE_RETOS_PENDIENTES` = 5), lo que pagan una lectura (5 monedas, 1 XP) y una
respuesta (2 monedas; acertar añade 3 monedas y 1 XP), el tope diario (60
monedas, 12 XP), el mínimo para abrir el nivel siguiente (3), lo más antigua
que puede llegar una lectura (7 días, la cola sin conexión) y la hora del
aviso por defecto (20:00). Ningún otro fichero lleva estos números.

## La bandeja

Es lo que cuenta para el freno: los retos vencidos (`vence_en <= ahora`, en
UTC), de retos activos y de píldoras activas, **menos el reto inmediato que
nunca se ha contestado** (`repasos = 0`). Ese se queda pegado a su píldora
(«te falta el reto», `ILecturaPildoraDAO.findPildorasConRetoPendiente`). Una
vez contestado, vuelve a la bandeja cuando le toca. La lista
(`findVencidos`) y el recuento (`contarVencidos`) comparten la misma condición
(`UsuarioRetoDAO.EN_LA_BANDEJA`): si cambia, cambia en los dos.

## «Leída» y «hecha» no salen del estado

`usuario_pildora.estado` solo dice dónde está la píldora (`DESCARTADA`,
`VISTA`, `EN_COLA`, `LEIDA`). Que esté **leída** sale de `lectura_pildora` y
que un reto esté **contestado**, de `respuesta_reto`. Motivo: al juntar un
invitado con una cuenta (`FusionadorConocimiento`) las lecturas y respuestas
pasan todas, pero de la fila de estado se queda la de la cuenta, que puede no
saber de la lectura. Por eso la cola, las elegibles, las nuevas y la biblioteca
miran las lecturas.

**Guardada** es la columna `usuario_pildora.guardada` (V52), no un estado:
terminar de leer una píldora guardada no la saca de «Guardadas». Las `GUARDADA`
de antes quedan `VISTA` y guardada.

## Errores con `motivo`

`ManejadorErroresConocimiento` (solo `/api/conocimiento`, antes que
`GlobalExceptionHandler`) contesta siempre `{"mensaje", "motivo", …}`. La app
decide por el `motivo`.

| Motivo | HTTP | Cuándo |
|---|---|---|
| `BANDEJA_LLENA` | 409 | hay retos esperando y la píldora es nueva (lleva `pendientes` y `limite`) |
| `NIVEL_CERRADO` | 409 | la píldora está en un nivel sin abrir |
| `RETO_NO_PENDIENTE` | 409 | el reto no ha vencido o no es de este usuario |
| `CLAVE_REUTILIZADA` | 409 | esa clave ya guardó otra cosa |
| `OPCION_INVALIDA` | 400 | la opción no es del reto |
| `PETICION_INVALIDA` | 400 | falta un campo, no tiene su formato o el JSON está mal formado |
| `LECTURA_ANTIGUA` | 400 | la lectura es de hace más de siete días |
| `NO_ENCONTRADO` | 404 | el recurso no existe |
| `TEMPORAL` | 503 / 500 | fallo de la base de datos o espera de bloqueo (503); error no previsto (500) |

**Solo 5xx se reintenta.** La app reintenta (con la misma clave) lo que falla
con 5xx o sin respuesta, y **nunca** un 400, un 404 ni un 409. Por eso un fallo
de la base no puede salir como 400 (lo que hace `GlobalExceptionHandler` con
cualquier `RuntimeException`): la app tiraría una lectura de su cola.
Las excepciones con motivo son `ConflictoConocimientoException` (409) y
`PeticionConocimientoException` (400). Quién pide lo dice `UsuarioDelToken`;
ningún endpoint acepta un `usuarioId` de fuera.

## El reloj

`RelojConocimiento` es el único «ahora» del módulo (nada de
`LocalDateTime.now()` ni `LocalDate.now()`). Los tests lo fijan sobreescribiendo
`ahora()` (`@MockitoSpyBean`); lo demás (`ahoraUtc`, `hoyDe`, `diaDe`,
`inicioDeDiaUtc`) sale de él. Los instantes se guardan en UTC y con
microsegundos; los días son los del usuario, en su zona (`ZonaUsuarioService`).

## Terminar una lectura (T-317)

`POST /api/conocimiento/lecturas` con `{clave, pildoraId, leidaUtc}` (`LecturaService`).
201 si es nueva y 200 si la clave ya estaba guardada. Contesta
`{premio, retoInmediato, retosProgramados, estado}`.

- **Hecha** = lectura terminada + reto inmediato contestado, acierte o no
  (`PildorasHechasService`, que sale de lecturas y respuestas). Una leída sin
  contestarlo es `FALTA_RETO`; sin reto inmediato, `HECHA` con leerla.
  `retoInmediato` nunca lleva la opción correcta.
- **El día es el de la lectura**, no el del envío: `leidaUtc` puede ser de hasta
  7 días atrás (si no, 400 `LECTURA_ANTIGUA`) y una hora futura se toma como
  ahora. El día es el de la zona del usuario (`RelojConocimiento.diaDe`).
- **Los retos**: el inmediato vence a la hora de la lectura; los demás, al
  empezar el día siguiente del usuario, así el freno no salta el primer día.
  Releer no programa nada (`retosProgramados` 0). Una píldora retirada se guarda
  sin retos nuevos.
- **Se paga solo la primera vez que se lee esa píldora**: 5 monedas y 1 XP.
  Releer da premio 0 y cuenta para la racha. Tope del día: 60 monedas y 12 XP
  sumando lecturas y respuestas (`PremioConocimientoService`); con el de monedas
  alcanzado, ni monedas ni XP. Ver `docs/decisiones/2026-12-21-conocimiento-premio.md`.
- **El reintento**: el usuario se bloquea antes de mirar la clave, así dos envíos
  a la vez van de uno en uno. Con la clave ya guardada, `premio` y
  `retosProgramados` son los de la primera vez; `retoInmediato` y `estado`, los
  de ahora. Una clave de otra píldora o de otra cuenta, 409 `CLAVE_REUTILIZADA`.
  No hay freno ni candado aquí: ya la ha leído.
- La clave debe ser un UUID canónico (`ClavesConocimiento`); si no, 400
  `PETICION_INVALIDA`, igual que una fecha que falta o no es ISO-8601.

## El aviso diario

`aviso_conocimiento` (V52): una fila por usuario (`activo`, `hora` local y
`ultimo_aviso`, el día en su zona). Sin fila vale lo de salida: activo, a las
20:00. La borra `LimpiadorConocimiento`, la exporta `ExportadorConocimiento`
(`aviso`) y `FusionadorConocimiento` la pasa a la cuenta si esta no tiene una.
