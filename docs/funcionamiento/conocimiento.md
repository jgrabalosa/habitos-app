# Norday Conocimiento: cómo funciona el backend

Módulo `conocimiento`, en `/api/conocimiento`. El contenido y su importador, en
`contenido-conocimiento.md`; las tablas, en `docs/Logicas/04-modelo-entidad-relacion.md`;
qué está desplegado, en `docs/despliegue.md`.

| Endpoint | Qué es |
|---|---|
| `GET` y `PUT /temas` | «Tus temas» |
| `GET /match` | las siguientes píldoras que se enseñan |
| `GET /biblioteca` | la colección entera |
| `GET /pildoras/{id}` | abrir una píldora: lo único que da el contenido |
| `POST` y `DELETE /pildoras/{id}/cola` | por leer y quitarla de ahí |
| `POST` y `DELETE /pildoras/{id}/descartar` | «No» y «Deshacer» |
| `PUT /pildoras/{id}/guardar`, `POST /pildoras/{id}/valoracion` | guardar y valorar (la app aún no valora) |
| `POST /lecturas` | terminar una lectura |
| `GET /bandeja`, `POST /retos/{id}/respuestas` | los retos, hoy apagados |
| `GET` y `PUT /aviso` | el aviso diario |

## Los números, en un sitio

`ParametrosConocimiento` (`conocimiento/.../model/`). Ningún otro fichero lleva estos
números; los de abrir niveles y ganar medallas son proporciones y están en
`ReglasSubtema`.

- **Lecturas y premio:** una lectura paga 5 monedas y 1 XP; una respuesta, 2 monedas,
  y acertar añade 3 monedas y 1 XP; tope diario, 60 monedas y 12 XP. Una lectura puede
  llegar hasta 7 días tarde (la cola sin conexión).
- **Match:** 5 píldoras de una vez (`PILDORAS_POR_MATCH`).
- **Medallas:** 50, 100, 250 y 250 monedas (`PUNTOS_MEDALLAS`).
- **Racha:** el primer protector a los 3 días, otro cada 7 y 2 como máximo.
- **Aviso:** a las 20:00 si no se elige otra hora, con 60 minutos de margen y hasta 14
  días sin leer (`DIAS_CON_AVISO`).
- **Retos:** freno con 5 atrasados (`LIMITE_ATRASADOS`), que no actúa los 3 primeros
  días de uso (`DIAS_SIN_FRENO`); 8 en la bandeja de una vez y por día tras una
  ausencia (`RETOS_POR_SESION`); vencen a 1, 7 y 21 días de leer (`DIAS_RETOS`).
- **Logros y ánimo:** en su sección.

## El interruptor de los retos

`ParametrosConocimiento.RETOS_ACTIVOS = false`: hasta que tengan su pantalla, los retos no se enseñan ni cuentan. Se pregunta siempre a `InterruptorRetos.activos()`, nunca a la constante: es un bean para que los tests de los retos lo enciendan (`@MockitoSpyBean`). Nada está borrado: el código, las tablas y los retos del contenido siguen.

Apagado: hecha = leída; `retoInmediato` siempre `null`; terminar una lectura no crea `usuario_reto`; la bandeja, vacía y a cero; el freno no actúa; contestar, 409 `RETO_NO_PENDIENTE`; cumplir el día es leer; los diez logros de `LogrosConocimientoInitializer.DE_RETOS`, inactivos (se alinean en cada arranque), y las series `CONO_MEMORIA` y `CONO_ACIERTOS`, fuera del progreso.

**Al encenderlos habrá que decidir qué pasa con lo leído mientras tanto:** esas píldoras no tienen filas en `usuario_reto` y pasarían de golpe de `HECHA` a `FALTA_RETO`.

Las secciones de abajo que hablan de la bandeja, el freno, la ausencia y contestar un reto cuentan cómo va **con los retos encendidos**.

## Temas y subtemas (V54)

Tema = `categoria_conocimiento` (la rama). **Subtema = `temario`** (la ruta). En la base y en el contenido los nombres no cambian; en pantalla nunca se dice «rama», «ruta» ni «nivel».

`SubtemasService` es la única cuenta de cómo va un usuario en cada subtema: las píldoras activas, cuántas ha leído, hasta qué nivel lo tiene abierto, cuántas medallas lleva y si lo tiene elegido. Las reglas están en `ReglasSubtema`, todas por proporción y hacia arriba:

| | Con cuántas leídas del subtema | Con 6 + 4 + 2 |
|---|---|---|
| Nivel 2 | un tercio de las de nivel 1 | 2 |
| Nivel 3 | la mitad de las de nivel 1 y 2 | 5 |
| Medallas | 1/4, 2/4, 3/4 y 4/4 del total | 3, 6, 9 y 12 |

Un nivel vacío no bloquea. Con menos de cuatro píldoras, las medallas que pedirían lo mismo se quedan en una, la más alta. **Lo abierto no se cierra y lo ganado no se quita:** `usuario_temario` guarda `nivel_abierto` y `medallas`, y vale el mayor entre eso y lo que salga de contar.

**Cuándo se guarda el nivel y las medallas en `usuario_temario`** (lo apagado lo guarda «Tus temas»): al terminar una lectura (`LecturaService`), al juntar un invitado con una cuenta (`FusionadorConocimiento`) y, al arrancar, a quien tenga medallas sin su logro (`LogrosSubtemasInitializer`), siempre por `SubtemasService.ponerAlDia`. Mira todos los subtemas, no solo el de la lectura: al juntar pueden subir varios a la vez. Siempre con la transacción abierta y el usuario ya bloqueado (dos lecturas a la vez no dan la misma medalla; lo prueba `LecturaConcurrenteTest`), y nunca hacia abajo: solo escribe si el nivel o las medallas calculados superan a los guardados.

### Las medallas son logros (T-387)

Cada medalla de un subtema (bronce, plata, oro y diamante) es un logro de verdad: sale en Logros, se celebra y se paga como los demás. La fuente es el número guardado en `usuario_temario.medallas`; los logros van detrás.

- **El catálogo sale del contenido** (`LogrosSubtemas.ponerCatalogoAlDia`): al arrancar (`LogrosSubtemasInitializer`) y al terminar `ImportadorContenido.importar` crea los que falten (nombre «Farolas · Bronce», recortado a 100 caracteres sin cortar el metal) y pone al día nombre, descripción, monedas y escalón, que sube si el subtema crece. Los de un subtema retirado se desactivan (si vuelve, se reactivan); los ya ganados se quedan en su dueño. Repetirlo no cambia nada. Con menos de cuatro píldoras hay menos logros, como medallas en la Biblioteca (`ReglasSubtema.cuartos`).
- **Código y serie llevan el id del subtema**, que no cambia: `CONO_SUBTEMA_12_BRONCE` (`_PLATA`, `_ORO`, `_DIAMANTE`) y serie `CONO_SUBTEMA_12`. El escalón es la cuenta de píldoras que pide cada cuarto.
- **Monedas** (`ParametrosConocimiento.PUNTOS_MEDALLAS`): las mismas que las series de Habits y Focus. Van aparte de las de la lectura y, como las de cualquier logro, no gastan el tope diario. Cambiar la cifra pone al día el catálogo en el siguiente arranque; a quien ya la tenga no se le paga la diferencia.
- **Cuándo se conceden:** en `SubtemasService.ponerAlDia`, donde ya se guardan las medallas: con la lectura, en su transacción y con el usuario bloqueado (`LogrosSubtemas.conceder`, que no da dos veces el mismo). Al juntar un invitado con una cuenta, la cuenta acaba con los de los dos y con los que salgan de sumar lo leído, una vez cada uno y sin celebrarlos.
- **Quien ya tenía medallas** recibe sus logros en el siguiente arranque (`LogrosSubtemasInitializer`, con `findUsuariosConMedallasSinLogro` y `SubtemasService.ponerAlDiaDe`, uno a uno en su transacción), sin celebración.
- **Campos nuevos en las respuestas (solo añadidos):** `POST /lecturas` mete los códigos en `premio.logros`, detrás de los demás (es lo que se celebra), y devuelve `logrosMedallas` junto a `medallas`, con el código de cada una (se calcula de `medallas`; un reintento contesta lo mismo, porque `premio_logros` de la fila los lleva). `GET /biblioteca` lleva `logro` en cada medalla. `GET /api/gamificacion/logros/progreso/{id}` lleva `nombre` en cada serie (null en las de siempre; el de las de subtema, el título, vía `ProgresoSeriesPort.nombres`) y una serie por subtema, con las píldoras que lleva leídas.

## «Tus temas»

`GET /api/conocimiento/temas` da los temas con sus subtemas (`elegido`, `leidas`, `total`), `nuevo` (aquí no ha elegido ni leído nada) y `retosActivos`. `PUT` con `{"apagados": [ids]}` deja esos apagados y los demás encendidos: se guarda **lo apagado**, así que un subtema nuevo nace encendido. Un id que ya no existe no cuenta; todos apagados, 400 `FALTA_UN_TEMA`. Si los únicos que tenía encendidos se retiran, valen todos: no se queda sin nada.

## Match (T-369)

`GET /api/conocimiento/match[?subtemaId=&excluir=12,15]` (`MatchService`) da unas
cuantas píldoras de golpe, para que la app no espere entre una y otra. **Solo lee:
no escribe nada en la base.** La app lo pide al abrirse y cada vez que le quedan
dos o menos en la mano, con `excluir` = las que ya tiene.

```json
{"pildoras": [{"pildora": {"id": 36, "titulo": "…", "gancho": "…", "nivel": 1, "minutos": 4, "imagenUrl": null,
                           "rama": {"id": 6, "codigo": "…", "nombre": "…", "icono": null, "color": "#2F8F83"},
                           "ruta": {"id": 9, "titulo": "…"}, "estado": "NUEVA", "guardada": false, "version": 1},
               "libro": "…", "autor": "…", "portadaSvg": "<svg…>",
               "subtema": {"id": 9, "titulo": "…", "leidas": 0, "total": 6}}],
 "fin": null, "porLeer": 0, "hayMas": false}
```

- **Cuáles:** las que el usuario aún no tiene (ni leídas ni por leer), de los
  subtemas que tiene elegidos y solo de los niveles abiertos. Máximo
  `PILDORAS_POR_MATCH` (5, en `ParametrosConocimiento`).
- **El orden:** primero las nuevas, al azar (`SorteoConocimiento`, su propio bean
  para que los tests lo fijen); al final las que apartó con un «No», primero la de
  hace más tiempo. Un «No» no es para siempre.
- **`subtemaId`:** solo ese subtema, lo tenga elegido o no. Sin él, los elegidos.
  Si no es un número, 400.
- **`excluir`:** ids separados por comas; no salen. Con la lista vacía y `fin`
  null, las que quedan son justo las excluidas: no es un final.
- **«Por leer» = `EN_COLA`:** lo que dejan «Leer» y «Luego» (`POST /pildoras/{id}/cola`,
  que no cambia). Nunca se cierra, aunque su nivel sí. `porLeer` cuenta las de todos
  los subtemas; `hayMas`, si le quedan por conseguir en subtemas que no está mirando.
- **`libro` y `autor`:** los de la primera fuente, o null. `portadaSvg`: null si
  no tiene dibujo. El texto de la píldora no viaja: sale solo por `GET /pildoras/{id}`.
- **`fin`**, solo sin píldoras (`FinMatch`), en este orden de comprobación:
  `SIN_PILDORAS` (no hay ninguna publicada), `CERRADAS` (quedan, pero en niveles
  sin abrir: salen al leer alguna de las que tiene por leer), `SUBTEMA` (se pidió
  uno solo y no le queda nada por conseguir), `POR_LEER` (las tiene todas y le
  falta leer) y `TODO_LEIDO`.

## La Biblioteca (T-370)

`GET /api/conocimiento/biblioteca` da la colección entera en una llamada. **Solo
lee**: la app la pide al abrir la pestaña y cada vez que cambia algo del usuario.
Código: `BibliotecaService`, `BibliotecaDTO`.

```json
{"porLeer": [31, 18],
 "temas": [{"id": 5, "codigo": "…", "nombre": "…", "icono": null, "color": "#D9663F",
   "subtemas": [{"id": 5, "codigo": "…", "titulo": "…", "elegido": true, "retirado": false, "leidas": 1, "total": 12,
     "medallas": [{"cuarto": 1, "pildoras": 3, "conseguida": false, "logro": "CONO_SUBTEMA_5_BRONCE"}],
     "pildoras": [{"id": 6, "estado": "LEIDA", "abierta": true, "titulo": "…", "minutos": 4, "guardada": false, "version": 1, "portadaSvg": "<svg…>"},
                  {"id": 18, "estado": "POR_LEER", "abierta": true, "titulo": "…", "minutos": 2, "guardada": true, "version": 3, "portadaSvg": null},
                  {"id": 7, "estado": "TAPADA", "abierta": true, "titulo": null, "minutos": null, "guardada": false, "version": null, "portadaSvg": null}]}]}]}
```

- **`porLeer`:** los ids de las que tiene por leer (en cola y sin leer, de
  subtemas que se publican), **de la más reciente a la más antigua** (por
  `fechaUltimaInteraccion`, y a igual fecha, por id).
- **`pildoras` de cada subtema:** primero las `LEIDA`, después las `POR_LEER` y
  al final las `TAPADA`; dentro de cada grupo, el orden del subtema.
- **De una `TAPADA` no viaja nada que diga cuál es:** solo `id`, `estado` y
  `abierta`; título, minutos, versión y dibujo van a null. Se consiguen en Match.
  `BibliotecaConocimientoTest` mira el JSON entero, no solo esos campos.
- **`abierta`:** si le puede salir ya en Match (su nivel está abierto). Las
  leídas y las por leer son siempre `true`.
- **`medallas`:** una por cuarto (1 a 4), con `pildoras`, cuántas hay que leer
  para ella (`ReglasSubtema.pildorasPara`), `conseguida` y `logro`, el código de
  su logro (T-387, ver «Las medallas son logros»). Una medalla ganada no
  se quita aunque el subtema crezca (se toma la mayor entre la guardada y la que
  toca).
- **Lo apagado:** un subtema apagado sale igual, con `elegido: false`, y lo leído
  se puede releer. Si todos los encendidos se retiran, valen todos (`elegido: true`),
  como en Match.
- **Lo retirado:** la píldora retirada (o de un subtema retirado) que leyó sale
  como `LEIDA` en su subtema, sin contar en `leidas` ni `total` mientras el
  subtema siga publicado. Si ya no queda ninguna publicada, el subtema sale con
  `retirado: true`, `elegido: false`, `leidas` = `total` = lo que leyó, y solo las
  medallas que ganó.

## La bandeja

`GET /api/conocimiento/bandeja` (`BandejaService`): los retos vencidos
(`vence_en <= ahora`, en UTC), de retos activos y de píldoras activas, del más
antiguo al más nuevo, ocho como mucho. **El reto inmediato no va nunca**, ni
antes ni después de contestarlo: va pegado a su píldora («te falta el reto»,
`ILecturaPildoraDAO.findPildorasConRetoPendiente`), se contesta una vez y no
vuelve. La lista (`findVencidos`) y los recuentos (`contarVencidos`,
`contarAtrasados`) comparten la misma condición (`UsuarioRetoDAO.DE_LA_BANDEJA`):
si cambia, cambia en todos. La bandeja no lleva nunca la correcta ni la explicación.
Respuesta: `{limite, pendientes, atrasados, faltan, retos}`.

## El freno

**Atrasado** = vencido **antes de hoy** (antes de que empiece el día del
usuario); los que vencen hoy no lo son, así quien va al día sigue leyendo.
`pendientes` y `atrasados` no pasan de 8, frene o no. **La primera píldora nueva
del día se abre siempre**; el freno actúa desde la segunda (al abrir una píldora
nueva, ver más abajo), y **nunca en los tres primeros días de uso**. Frena si se
dan las tres cosas:

- 5 o más atrasados (`LIMITE_ATRASADOS`);
- hoy ya ha **estrenado** una píldora: una lectura de hoy de una píldora cuya
  primera lectura es de hoy (`ILecturaPildoraDAO.haEstrenadoPildoraEl`); releer
  una de otro día no cuenta, y una lectura hecha sin conexión cuenta en su `dia`
  guardado, no en el día en que llega;
- más de `DIAS_SIN_FRENO` días distintos de uso (los que tienen lectura o
  respuesta, `RachaService.dias`), contando hoy.

`faltan` es 0 si no frena; si frena, `atrasados - 4`. Tras leer la primera del
día puede pasar de 0 a más: es lo que se busca. «Hoy» es el del usuario en su
zona (`zona-horaria.md`).
`BandejaService.estado` solo lee: lo llaman lecturas de solo lectura.

## La ausencia

Si hay más de 8 vencidos, al pedir la bandeja los 8 más antiguos se quedan y los
demás se reparten a 8 por día desde mañana (`repartirAtrasados`): quien vuelve
tras dos semanas encuentra 8 retos, no 30. Solo cambia `vence_en`: ni la
estabilidad ni la dificultad ni los repasos. Solo escribe (y bloquea al usuario)
cuando hay más de 8; con 8 o menos la petición no bloquea. Pedirla otra vez no
mueve nada.

## Contestar un reto (T-318)

`POST /api/conocimiento/retos/{id}/respuestas` con `{clave, opcion}` (`RespuestaService`).
201 si es nueva y 200 si la clave ya estaba guardada. `opcion` y `correcta` son la
posición en la lista que mandó el servidor, desde 0.
Contesta `{acierto, correcta, explicacion, premio, vuelveEnDias, pendientes, faltan, pildoraHecha}`.

- **Paga** 2 monedas, y 3 más y 1 XP si acierta, dentro del tope del día. Fallar
  nunca resta.
- **Vuelve** al empezar el día que toca del usuario (`ProgramadorRepaso`, FSRS),
  no a la misma hora. Los días entre repasos son **días naturales del usuario**,
  no horas: contestar de noche y repasar por la mañana es «otro día»; con horas
  sería el mismo y el reto no se alejaría nunca.
- **Leer la píldora es el primer repaso.** En la primera respuesta a un reto no
  inmediato, FSRS parte de lo que valdría haber acertado al leerla (el estado de
  un primer `BIEN`) y cuenta los días desde la **última lectura** de la píldora
  (`findUltimoDiaPorPildora`): releerla mueve ese origen. Antes lo trataba como
  si nunca se hubiera visto y un acierto a los 7 días volvía a los 2. Sin
  ninguna lectura guardada se queda como antes. Solo afecta a la primera
  respuesta de cada reto; después manda lo guardado en el repaso.

  | Días desde la lectura | Acierto: vuelve en | Fallo: vuelve en |
  |---|---|---|
  | 1 | 7 | 1 |
  | 7 | 21 | 1 |
  | 21 | 33 | 1 |

  Acertar a los 7 días deja la estabilidad en 21,4114.
- **El inmediato** se contesta una vez (si no, pagaría cada vez): `vuelveEnDias`
  es `null`, su estabilidad y dificultad se quedan en 0 y su `vence_en` no cambia.
  Otra vez, 409 `RETO_NO_PENDIENTE`. Si la píldora se leyó antes de tener ese
  reto, se crea su repaso al contestarlo.
- **Errores**: 400 `PETICION_INVALIDA` (clave), 400 `OPCION_INVALIDA`, 404
  `NO_ENCONTRADO` (no existe o está retirado), 409 `RETO_NO_PENDIENTE` (no ha
  vencido o el usuario no lo tiene), 409 `CLAVE_REUTILIZADA` (otro reto, otra
  opción u otra cuenta).
- **El reintento**: bloquea al usuario antes de mirar la clave; el acierto y el
  premio son los guardados, lo demás (`pendientes`, `faltan`, `pildoraHecha`),
  los de ahora.

## «Leída» y «hecha» no salen del estado

`usuario_pildora.estado` solo dice dónde está la píldora (`DESCARTADA`,
`VISTA`, `EN_COLA`, `LEIDA`). Que esté **leída** sale de `lectura_pildora` y
que un reto esté **contestado**, de `respuesta_reto`. Motivo: al juntar un
invitado con una cuenta (`FusionadorConocimiento`) las lecturas y respuestas
pasan todas, pero de la fila de estado se queda la de la cuenta, que puede no
saber de la lectura. Por eso lo por leer, Match y la Biblioteca miran las lecturas.
**Excepción:** lo que el invitado tenía **por leer** (`EN_COLA`) sigue por leer
aunque la cuenta tuviera esa píldora apartada (`DESCARTADA`) o vista (`VISTA`): la
fila de la cuenta pasa a `EN_COLA` con la fecha del invitado. Una que la cuenta ya
tiene `LEIDA` no cambia.

**Guardada** es la columna `usuario_pildora.guardada` (V52), no un estado:
terminar de leer una píldora guardada no la saca de «Guardadas». Las `GUARDADA`
de antes quedan `VISTA` y guardada.

## Rutas y candado (T-319)

Las píldoras van en **rutas** (en la base y en el código, `temario`; en pantalla,
los subtemas) con niveles 1, 2 y 3.

**El candado.** Es el de `ReglasSubtema` (la tabla de «Temas y subtemas»), el mismo
para todos: cuenta lo **leído de todo el subtema**, no solo del nivel anterior. El
primer nivel siempre está abierto. Las sueltas (sin ruta o de una ruta retirada) no
tienen candado, pero tampoco salen en Match ni en la Biblioteca. Lo aplican
`SubtemasService.cerradas` y `SubtemasService.faltanPara`.

- **Lo ya abierto no se cierra** (`usuario_temario.nivel_abierto`).
- **Lo que está por leer (`EN_COLA`) se abre siempre**, aunque su nivel esté
  cerrado; también lo ya leído (`HECHA` o `FALTA_RETO`). Nunca son `BLOQUEADA`.
- `faltan` (en el 409 `NIVEL_CERRADO`) es cuántas más del subtema hay que leer
  para que le salga esa píldora.
- El texto del 409 es «Esta aún no ha salido…»: no habla de niveles.

## El resumen de píldora (T-319)

`PildoraResumenDTO` es lo que pintan **todas** las listas: sin contenido ni
tarjetas, a propósito, porque si viajara ahí se saltaría el freno. `estado`, por
este orden: `HECHA` → `FALTA_RETO` (leída, sin contestar el inmediato) →
`EN_COLA` (por leer) → `BLOQUEADA` (nivel cerrado) → `NUEVA`. `guardada` va aparte del
estado. `ruta` es null en una suelta; `rama`, la categoría principal.
`version` (la de la píldora) sube cuando cambia el texto: la app la mira para
saber si la copia que guarda está al día. También va en el detalle.

Quien haga una lista usa `ResumenPildoraService.resumenes(usuario, pildoras)`:
hace las consultas una vez por lista y no una por píldora. No montes el
resumen a mano.

## Abrir una píldora (T-320)

`GET /api/conocimiento/pildoras/{id}` (`PildoraService.abrir`) es **el único
punto por el que sale el contenido**: los campos del resumen, a la misma altura,
y `tipo`, `tarjetas`, `fuentes`, `autores`, `audioUrl`, `audioSegundos`, `leida` y
`retoInmediato` (null si no tiene o ya está contestado; nunca lleva la correcta);
los campos del resumen incluyen `version`.

El orden de las comprobaciones:
1. No existe, o está retirada y **no la ha leído**: 404 `NO_ENCONTRADO`.
2. **Ya leída** (hay una `lectura_pildora`): se abre siempre, también retirada y
   con el freno puesto. No se mira nada más.
3. Su nivel sin abrir, y no la tiene por leer (`EN_COLA`): 409 `NIVEL_CERRADO`
   (`faltan`). La que tiene por leer se abre aunque su nivel esté cerrado.
4. Si el freno actúa (5 retos atrasados o más, hoy ya ha estrenado una píldora y
   lleva más de 3 días de uso; ver «El freno»): 409 `BANDEJA_LLENA`
   (`pendientes`, `limite` 5, `faltan` = `atrasados - 4`). La primera píldora
   nueva del día pasa siempre. Si se dan los dos, manda `NIVEL_CERRADO`:
   contestar retos no lo abriría.

**Abrir no escribe nada**: ni fila en `usuario_pildora`, ni lectura, ni pago;
eso es terminar la lectura (`LecturaService`). **Guardar una sin leer no la lee**:
el freno y el candado miran `lectura_pildora` (y el candado, además, si está por leer).

## Por leer, «No», guardar y valorar

Las listas y pantallas de antes de Match (`/pildoras/siguiente`, `/primeras`,
`/coleccion` y `/{id}/match`, `/cola`, `/hoy`, `/rutas`, `/categorias` y
`/preferencias`) se quitaron en T-373 y no vuelven: el contenido solo sale por
`GET /pildoras/{id}`.

- **«Por leer»** («Leer» y «Luego» de Match): `POST /pildoras/{id}/cola` (204; ya en cola o
  leída no cambia nada; nivel cerrado, 409) y `DELETE /pildoras/{id}/cola` (204;
  cuenta como un «No» y vuelve a Match más adelante; si no estaba, nada). Repetir
  una acción no cambia nada ni falla.
- **Guardar** (`PUT /pildoras/{id}/guardar`) vale también sin haber leído. Una
  sin leer, con el nivel abierto, queda además **por leer** (`EN_COLA`): tendría
  que poder verse en alguna parte; con el nivel cerrado, `VISTA`. Una ya por leer
  no cambia de puesto. La **valoración** exige haber leído (400 si no).
- **«No»** (`POST /pildoras/{id}/descartar`, 200): la aparta (`DESCARTADA`,
  `num_descartes` + 1, fecha nueva). Una por leer o leída no se aparta.
  **«Deshacer»** (`DELETE /pildoras/{id}/descartar`, 204): la deja `VISTA` con un
  descarte menos (nunca por debajo de 0); si no estaba apartada, no hace nada,
  así que repetirlo es inofensivo.

## La racha

Viaja en la respuesta de la lectura (`POST /lecturas`, ver «Terminar una lectura»).
Es `RachaDTO.de`.

- **La racha** no se guarda: sale de los días con alguna lectura o respuesta
  (`CalculoRacha`, `RachaService`), así que una lectura que llega tarde con su
  `dia` de verdad rellena su hueco sola. Se recorren los días del más antiguo a
  hoy: uno con actividad suma; uno sin ella gasta un protector o, si no queda
  ninguno, la racha vuelve a 0. Hoy sin actividad aún no es un hueco. Se gana un
  protector al llegar a 3 días y a cada múltiplo de 7, con 2 como máximo. El día
  protegido no suma. `mejor` (la más larga) no sale en el JSON: es de los logros.

Ejemplo: actividad los días 1, 2 y 3 (la racha es 3 y gana un protector). Con hoy
= 5, el día 4 no hubo nada: lo gasta el protector, `dias` 3, `protectores` 0,
`protegidaAyer` true. Si el 5 también lee: `dias` 4, `hoyCuenta` true. Con hoy = 6
y nada el 5, ya no queda protector y la racha vuelve a 0.

## Logros y ánimo de Nori (T-322)

**Logros.** 26 fijos, con `origenApp = conocimiento` (`LogrosConocimientoInitializer`): 17 en seis
series con medalla y 9 sueltos; 2600 monedas en total, lo mismo que los de Focus. Los de los
subtemas van aparte («Las medallas son logros»). Los mira
`LogrosConocimientoService.evaluar` desde `PremioConocimientoService.pagar`, tras dar
la XP y antes de contar los nuevos («después − antes»), así que salen en `premio.logros` (en el
orden en que se dan) y se guardan en la fila: un reintento con la misma clave devuelve el premio
guardado y no los mira otra vez. Lo llaman la lectura y la respuesta, con el usuario ya bloqueado.
Son logros **de estado**: se miran cada vez, así que una lectura que llega tarde también los da. No
se retiran nunca. Sus monedas no cuentan para el tope diario y se dan aunque el tope esté alcanzado.
Por qué son estos: `docs/decisiones/2026-12-22-logros-conocimiento.md`.

**Con los retos apagados** (ver «El interruptor de los retos»), 10 de los 26 están inactivos
(`activo = false`: no salen en la lista ni se conceden; quien ya tenga uno lo conserva) y
`COMPLETO` es haber leído hoy: la bandeja ya no cuenta.

| Código | Nombre | Categoría | Nivel | Medalla | Puntos | Se da cuando | De dónde sale |
|---|---|---|---|---|---:|---|---|
| `CONO_PRIMERA_PILDORA` | Primera píldora | Inicio | Fácil | — | 50 | hay alguna píldora **leída** | `lectura_pildora` |
| `CONO_PRIMER_ACIERTO` | Primer acierto | Inicio | Fácil | — | 50 | 1 acierto en total (vale el inmediato) | `respuesta_reto` |
| `CONO_PRIMER_REPASO` | Te acordabas | Inicio | Fácil | — | 50 | 1 acierto en un reto que no es el inmediato | `respuesta_reto`, `reto` |
| `CONO_RACHA_3` | Tres días de curiosidad | Constancia | Fácil | bronce | 50 | `mejor` de la racha ≥ 3 | los días de lecturas y respuestas |
| `CONO_RACHA_7` | Una semana de curiosidad | Constancia | Medio | plata | 100 | `mejor` de la racha ≥ 7 | los días de lecturas y respuestas |
| `CONO_RACHA_30` | Un mes de curiosidad | Constancia | Difícil | oro | 250 | `mejor` de la racha ≥ 30 | los días de lecturas y respuestas |
| `CONO_DIAS_15` | Quince días contigo | Constancia | Fácil | bronce | 50 | 15 días distintos con alguna lectura o respuesta | `lectura_pildora`, `respuesta_reto` |
| `CONO_DIAS_40` | Cuarenta días contigo | Constancia | Medio | plata | 100 | 40 días distintos con alguna lectura o respuesta | `lectura_pildora`, `respuesta_reto` |
| `CONO_DIAS_100` | Cien días contigo | Constancia | Difícil | oro | 250 | 100 días distintos con alguna lectura o respuesta | `lectura_pildora`, `respuesta_reto` |
| `CONO_DE_VUELTA` | Qué alegría verte | Constancia | Fácil | — | 50 | alguna vez ha vuelto tras 3 días enteros o más sin actividad | los días de lecturas y respuestas |
| `CONO_PRIMERA_A_7_DIAS` | Una semana después | Memoria | Medio | — | 100 | 1 reto **recordado** la primera vez que se contestaba | `respuesta_reto`, `lectura_pildora` |
| `CONO_MEMORIA_10` | Se te queda | Memoria | Fácil | bronce | 50 | 10 retos distintos **recordados** | `respuesta_reto`, `lectura_pildora` |
| `CONO_MEMORIA_25` | Bien guardado | Memoria | Medio | plata | 100 | 25 retos distintos **recordados** | `respuesta_reto`, `lectura_pildora` |
| `CONO_MEMORIA_40` | Esto ya es tuyo | Memoria | Difícil | oro | 250 | 40 retos distintos **recordados** | `respuesta_reto`, `lectura_pildora` |
| `CONO_DEL_FALLO` | Ahora sí | Memoria | Fácil | — | 50 | 1 acierto en un reto que antes había fallado | `respuesta_reto` |
| `CONO_50_ACIERTOS` | Memoria en forma | Volumen | Medio | bronce | 100 | 50 aciertos en total, contando los repetidos | `respuesta_reto` |
| `CONO_150_ACIERTOS` | Memoria de elefante | Volumen | Medio | plata | 100 | 150 aciertos en total, contando los repetidos | `respuesta_reto` |
| `CONO_300_ACIERTOS` | Trescientos aciertos | Volumen | Medio | oro | 100 | 300 aciertos en total, contando los repetidos | `respuesta_reto` |
| `CONO_PILDORAS_10` | Diez píldoras | Volumen | Medio | bronce | 100 | 10 píldoras **leídas** (con los retos apagados, hecha = leída) | `lectura_pildora`, `respuesta_reto`, `reto` |
| `CONO_PILDORAS_20` | Veinte píldoras | Volumen | Medio | plata | 100 | 20 píldoras **leídas** (ídem) | `lectura_pildora`, `respuesta_reto`, `reto` |
| `CONO_PILDORAS_30` | Treinta píldoras | Volumen | Medio | oro | 100 | 30 píldoras **leídas** (ídem) | `lectura_pildora`, `respuesta_reto`, `reto` |
| `CONO_NIVEL_COMPLETO` | Tanda completa | Volumen | Medio | — | 100 | una tanda (nivel) activa con **3 píldoras o más**, todas hechas | `pildora`, lecturas y respuestas |
| `CONO_RUTAS_1` | Colección completa | Volumen | Medio | bronce | 100 | 1 colección (ruta) activa con **5 píldoras o más**, entera | `pildora`, lecturas y respuestas |
| `CONO_RUTAS_3` | Tres colecciones | Volumen | Medio | plata | 100 | 3 colecciones activas con **5 píldoras o más**, enteras | `pildora`, lecturas y respuestas |
| `CONO_TRES_RAMAS` | Un poco de todo | Variedad | Medio | — | 100 | hechas en 3 temas (ramas principales) distintos | `pildora_categoria`, lecturas y respuestas |
| `CONO_RELECTURA` | Otra vez, otro día | Exploración | Fácil | — | 50 | alguna píldora leída en 2 días distintos | `lectura_pildora` |

- **Recordado** = un reto que no es el inmediato, acertado tras 7 días o más
  (`DIAS_PARA_RECORDAR`) sin contestarlo **ni leer su píldora**. Cada reto cuenta una vez. Fallar no
  resta: solo lo retrasa. Lo saca una sola consulta (`IRespuestaRetoDAO.resumenParaLogros`).
- **Los mínimos** (`MINIMO_NIVEL_PARA_LOGRO` = 3, `MINIMO_RUTA_PARA_LOGRO` = 5): con una sola
  píldora por tanda, «Tanda completa» saltaba con la primera lectura. **Una colección de menos de 5
  píldoras no da «Colección completa».**
- **La racha** es la de «La racha», con sus protectores: un día salvado no suma pero no la corta.
  Se mira la mejor y no la de hoy, para que cuente la lectura que llega tarde y rellena un hueco.
- Una leída sin hacer (reto inmediato pendiente) no cuenta para píldoras, ramas, niveles ni rutas.
- **Consultas.** Cada una se hace solo si falta algún logro que salga de ella: nueve como mucho
  para mirarlos, y ninguna a quien los tiene todos (`LogrosConocimientoTest` las cuenta). Un logro
  nuevo va en su grupo (`mirarPildoras`, `mirarRespuestas`, `mirarDias`), no con una consulta suelta.
- **El progreso de las series** (`ProgresoSeriesConocimiento`) usa las mismas cuentas. La racha que
  enseña es la de hoy, no la mejor.
- **Los textos de los que ya existen no se tocan al arrancar**, solo su serie: cambiar un nombre en
  una base con datos pide migración. La app traduce por código, así que ahí no se nota: tras
  T-373, en una base que ya los tenía el logro sigue con su texto de antes y la app enseña el nuevo.

**Ánimo.** `CumplimientoDiarioConocimiento` es el puerto de Conocimiento para
`CumplimientoCombinado`. «Actividad» = un día con alguna lectura o respuesta. Solo lee; no guarda
nada ni llama a `registrarDiaCompleto`. Constantes en `ParametrosConocimiento`: `DIAS_EN_USO = 14`,
`DIAS_CON_ACTIVIDAD_PARA_EN_USO = 3`, `DIAS_SIN_ACTIVIDAD_PARA_AUSENTE = 3`.

| Método | Respuesta |
|---|---|
| `enUso` | actividad en 3 días distintos de los últimos 14 (contando hoy) |
| `usoReciente` | alguna actividad en esos 14 días |
| `comoVaHoy` | `COMPLETO`: actividad hoy y bandeja vacía (o los retos apagados); `EMPEZADO`: actividad hoy con retos aún en la bandeja; `AUSENTE`: 3 días enteros o más sin actividad antes de hoy, desde el último día con actividad o desde el alta si es posterior o no hay ninguno; `SIN_EMPEZAR`: lo demás |
| `hoyCumplido` | `comoVaHoy == COMPLETO` |
| `comoVaLosProximosDias` | la misma cuenta de ausencia para cada día siguiente sin más actividad |

Un usuario que no existe: `false` y `SIN_EMPEZAR`. **Dependencias:** solo DAOs, `RachaService`,
`RelojConocimiento` y `ZonaUsuarioService`. `MascotaService` depende de este puerto y
`PremioConocimientoService` de `MascotaService`: inyectar aquí `PremioConocimientoService`,
`BandejaService` o `RespuestaService` cerraría un ciclo y el servidor no arrancaría.

## Las tarjetas

Tipos: `NORI_APERTURA`, `PREGUNTA`, `CONTENIDO`, `FINAL` y `NORI_CIERRE`; el
texto sale tal cual está guardado. Cada tarjeta puede llevar `visualSvg` y una
animación `visualAnimado` (V53, el JSON de Lottie como texto, siempre junto a su
dibujo fijo). Todo es opcional y el número de tarjetas es libre: nada las cuenta
ni falla porque falten. `portadaSvg` es el `visualSvg` de la apertura (null si no
lo lleva) y no va en el resumen: pesaría en las listas.

## Errores con `motivo`

`ManejadorErroresConocimiento` (solo `/api/conocimiento`, antes que
`GlobalExceptionHandler`) contesta siempre `{"mensaje", "motivo", …}`. La app
decide por el `motivo`.

| Motivo | HTTP | Cuándo |
|---|---|---|
| `BANDEJA_LLENA` | 409 | El freno actúa y la píldora es nueva: 5 retos atrasados o más, ya ha estrenado una píldora hoy y lleva más de 3 días de uso (lleva `pendientes`, `limite` y `faltan`, cuántos contestar para abrir otra) |
| `NIVEL_CERRADO` | 409 | la píldora está en un nivel sin abrir |
| `RETO_NO_PENDIENTE` | 409 | el reto no ha vencido o no es de este usuario |
| `CLAVE_REUTILIZADA` | 409 | esa clave ya guardó otra cosa |
| `OPCION_INVALIDA` | 400 | la opción no es del reto |
| `PETICION_INVALIDA` | 400 | falta un campo, no tiene su formato o el JSON está mal formado |
| `LECTURA_ANTIGUA` | 400 | la lectura es de hace más de siete días |
| `FALTA_UN_TEMA` | 400 | ha apagado todos los temas |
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
`{premio, retoInmediato, retosProgramados, diasRetos, estado, subtema, medallas, logrosMedallas, hanSalido, racha}`.

- **Lo que se ha ganado en el subtema (T-371)**: `subtema` es `{id, titulo, leidas, total}`
  tal como queda tras la lectura (null si la píldora no tiene subtema o está
  retirado; una píldora retirada no cuenta en `leidas` ni en `total`).
  `medallas` son los cuartos (1 a 4) ganados **con esta lectura**: los que antes
  no tenía y ahora sí. `hanSalido` es verdadero si se ha abierto un nivel en el que
  hay alguna píldora aún sin leer (abrir un nivel vacío no cuenta). `racha` es
  la de «La racha» (`RachaDTO.de`). Releer no da medallas. Cada medalla es un
  logro (T-387): `logrosMedallas` trae su código y también va al final de
  `premio.logros`; sus monedas las paga el logro, no la lectura.
- **Hecha** (con los retos encendidos; apagados, leída es hecha) = lectura
  terminada + reto inmediato contestado, acierte o no (`PildorasHechasService`, que
  sale de lecturas y respuestas). Una leída sin contestarlo es `FALTA_RETO`; sin reto inmediato, `HECHA` con leerla.
  `retoInmediato` nunca lleva la opción correcta.
- **El día es el de la lectura**, no el del envío: `leidaUtc` puede ser de hasta
  7 días atrás (si no, 400 `LECTURA_ANTIGUA`) y una hora futura se toma como
  ahora. El día es el de la zona del usuario (`RelojConocimiento.diaDe`).
- **Los retos** (solo encendidos): el inmediato vence a la hora de la lectura y no va
  nunca a la bandeja; los demás, en su orden, al empezar el día 1, 7 y 21 desde la lectura
  (`DIAS_RETOS`; con más de tres, el último se repite). `diasRetos` dice a
  cuántos días vuelve cada uno que se ha creado (`[]` si ninguno, también al
  releer). El puesto lo gasta también el reto que el usuario ya tiene: uno nuevo
  no se cuela en su sitio. Releer no programa nada (`retosProgramados` 0). Una
  píldora retirada se guarda sin retos nuevos.
- **Se paga solo la primera vez que se lee esa píldora**: 5 monedas y 1 XP.
  Releer da premio 0 y cuenta para la racha. Tope del día: 60 monedas y 12 XP
  sumando lecturas y respuestas (`PremioConocimientoService`); con el de monedas
  alcanzado, ni monedas ni XP. Ver `docs/decisiones/2026-12-21-conocimiento-premio.md`.
- **El reintento**: el usuario se bloquea antes de mirar la clave, así dos envíos
  a la vez van de uno en uno. Con la clave ya guardada, `premio`,
  `retosProgramados` y `diasRetos` son los de la primera vez (los días, los que
  les tocaban por su puesto: `vence_en` cambia al contestarlos); `medallas` y
  `hanSalido`, los de la fila de la lectura (columnas `medallas` y `abrio_nivel`
  de `lectura_pildora`, V54); `retoInmediato`, `estado`, `subtema` y `racha`, los
  de ahora. Una clave de otra píldora o de otra cuenta, 409 `CLAVE_REUTILIZADA`.
  No hay freno ni candado aquí: ya la ha leído.
- La clave debe ser un UUID canónico (`ClavesConocimiento`); si no, 400
  `PETICION_INVALIDA`, igual que una fecha que falta o no es ISO-8601.

## El aviso diario

`aviso_conocimiento` (V52): una fila por usuario (`activo`, `hora` local y
`ultimo_aviso`, el día en su zona). Sin fila vale lo de salida: activo, a las
20:00. La borra `LimpiadorConocimiento`, la exporta `ExportadorConocimiento`
(`aviso`) y `FusionadorConocimiento` la pasa a la cuenta si esta no tiene una.

**Qué dice (T-372).** Con los retos encendidos, los pendientes primero; si no,
«Tienes «…» esperándote» si hay algo por leer y «¿Una de …?» con un subtema
de `MatchService.elegibles`; sin nada de eso, calla, y se calla a los 14 días
sin leer (`DIAS_CON_AVISO`). Detalle en `docs/Logicas/03-calculos-y-logica.md`.

**Un solo interruptor (T-343).** El aviso de Conocimiento manda solo
`aviso_conocimiento.activo`. «Avisos de Norday» (`usuario.avisos_app`) es un
ajuste de Habits (`AvisosAppScheduler`) y las dos consultas de candidatos
(`findUsuariosConRetosEnBandeja`, `findUsuariosConActividadDesde`) ya no lo
miran.

## El correo de bienvenida

Conocimiento tiene el suyo (T-343): `conocimiento.email.bienvenida.*` en los
tres bundles `conocimiento*.properties`, con el mismo juego de claves que el de
Focus. Se manda con la cabecera `X-Norday-App: conocimiento`; ver
`docs/funcionamiento/textos.md`. El segundo párrafo (T-385) cuenta lo que la app
hace hoy: en Match se muestran unas cuantas píldoras, la persona elige cuál leer
y las leídas se quedan en la Biblioteca.
