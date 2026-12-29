# Contenido de Norday Conocimiento: la carpeta y su validación

T-324 y T-325. El contenido (ramas, rutas, píldoras y retos) se escribe en
ficheros de texto en otro repositorio. `LectorContenido` **lee la carpeta y la
valida entera**, sin tocar la base de datos (T-324); `ImportadorContenido` **la
carga** (T-325, más abajo). No hay endpoint: se lanza con el comando
`importar-contenido`, a mano y pocas veces (staging primero, luego producción). El lector es solo
lectura: repetirlo o lanzarlo dos veces a la vez da lo mismo.

Código en `com.norday.conocimiento.contenido`. Un ejemplo completo que se lee
sin errores ni avisos: `conocimiento/src/test/resources/contenido-ejemplo/`.

## Qué devuelve

- `ContenidoLeido(ramas, fuentes, rutas, pildoras, codigosEnBorrador, avisos)`:
  `record` sin JPA, listas nunca null, lo opcional que falta es null.
  `codigosEnBorrador` son los `codigo` de **todos** los borradores, también los
  que tienen problemas y no están en `pildoras`: el importador los usa para no
  retirar por error una píldora que alguien está revisando.
- Con algún `ERROR`, `ContenidoInvalidoException`: lleva **todos** los
  `Problema` (errores y avisos, errores primero), uno por línea en el mensaje.
- `Problema(gravedad, fichero, campo, mensaje)`; `toString`:
  `ERROR rutas/cocina/pan/01-x.md · retos[1].correcta · tiene que estar entre 0 y 2`.
  `fichero` es relativo a la carpeta y con `/`; `campo` es null si es el fichero
  entero. Son textos para quien publica, no van a los bundles.
- Ficheros siempre en orden alfabético: la salida no cambia entre máquinas.
- Un **borrador** con algún error no entra en `pildoras` (podrían faltarle
  campos); uno sin errores, sí. El importador no carga ninguno de los dos.

## La carpeta

```text
ramas.yaml                                  # todas las ramas, en una lista
fuentes/<codigo>.yaml                       # una fuente por fichero
rutas/<rama>/<ruta>/ruta.yaml               # carpetas = codigo de la rama y de la ruta
rutas/<rama>/<ruta>/NN-<nombre>.md          # una píldora; NN es su orden en la ruta
rutas/<rama>/<ruta>/NN-<nombre>-<algo>.svg  # sus dibujos
rutas/<rama>/<ruta>/NN-<nombre>-<algo>.json # sus animaciones (Lottie)
```

Lo demás de la raíz y todo lo que empieza por punto no se mira. En una ruta solo
caben esos cuatro tipos de fichero; en `fuentes/`, solo `.yaml`. Un enlace
simbólico es un error. UTF-8 estricto (un byte inválido es un error), se tolera
BOM y `\r\n`.

`codigo`: `^[a-z0-9]+(-[a-z0-9]+)*$`, 100 caracteres (50 en las ramas). Es la
clave para siempre. No se repite entre cosas del mismo tipo (rutas: en todas las
ramas; retos: en todas las píldoras).

## Lectura segura

YAML con `SafeConstructor` y claves repetidas prohibidas (nunca `new Yaml()` a
secas): un tipo de Java en el YAML es un error. Un error de sintaxis da la línea
**del fichero** (en un `.md` la cabecera empieza en la línea 2). Cada campo se
saca con su tipo: un número donde va texto es un error que lo explica (`tiene que
ser texto: ponlo entre comillas`), nunca un `ClassCastException`. Un campo que
no esté en las tablas es un error (así se ven las erratas). `procedencia`,
`revision` y `variantes` se admiten y no se miran. El peso máximo se mira
**antes** de leer: 200 KB por `.yaml` y `.md`, 64 KB por `.svg`, 256 KB por `.json`.

## Los campos

Un número tras un campo es su máximo de caracteres.

| Fichero | Campo | Obligatorio | Valor |
|---|---|---|---|
| `ramas.yaml` | `ramas:` lista | sí | al menos una |
| | `codigo`, `nombre` | sí | nombre, 100 |
| | `descripcion` / `icono` | no | 200 / 50 |
| | `color` | no | `"#RRGGBB"`, entre comillas |
| | `orden` | sí | entero desde 1, sin repetir |
| fuente | `codigo` | sí | igual que el nombre del fichero |
| | `tipo` | sí | `libro`, `paper`, `dominio-publico` |
| | `titulo` | sí | 300 |
| | `autor`, `anio`, `url`, `licencia` | no | 200; entero; `https://` 500; 30 |
| `ruta.yaml` | `codigo`, `titulo` | sí | codigo = su carpeta; título 200 |
| | `descripcion` | no | 500 |
| | `orden` | sí | entero desde 1, sin repetir en la rama |

Cabecera de una píldora (`---` … `---`; la rama, la ruta y el orden salen de su
sitio):

| Campo | Obligatorio | Valor |
|---|---|---|
| `codigo` | sí | |
| `version` | sí | entero desde 1; sube cuando cambia texto, dibujo o animación (la app renueva con ella la copia del móvil) |
| `estado` | sí | `borrador` (se revisa, no se carga), `aprobada`, `retirada` |
| `nivel` | sí | 1, 2 o 3 |
| `tipo` | sí | `concepto` o `hilo` |
| `hilo` | solo si `tipo: hilo` | 100; en las de concepto no va |
| `titulo` | sí | 200 |
| `gancho` | sí | 300; mejor hasta 15 palabras |
| `minutos` | sí | 1 a 10 |
| `licencia` | sí | `texto-propio`, `cc-by`, `cc0`, `dominio-publico` |
| `estructura` | no | `historia`, `mito-refutacion`, `pregunta-respuesta`, `autores-chocan`, `experimento-mental` |
| `visual` | no | informativo: `ninguno`, `linea-tiempo`, `comparacion`, `causa-efecto`, `proceso`, `espectro`, `esquema`, `grafico` |
| `mito` | no | 300 |
| `hecho_por`, `juicio` | no | 30 |
| `imagen_url` | no | `https://`, 500 |
| `fuentes` | sí | lista de códigos de fuente, al menos una, sin repetir |
| `autores` | no | nombres citados sin libro entre las fuentes, 200 cada uno |
| `audio` | no | `tipo` (`voz-quim`, `voz-ia`), `url` (`https://….mp3`, 500), `segundos` (1 a 1800): los tres |
| `retos` | sí | de 2 a 4, exactamente uno con `inmediato: true` |

Cada reto: `codigo`, `inmediato`, `enunciado` (500), `opciones` (2 a 4,
distintas, 300), `correcta` (**posición desde 0**), `explicacion` (1000); todos
obligatorios. Los que no son inmediatos vuelven, por orden, 1, 7 y 21 días
después de leer: **el orden importa**. (Hoy los retos están apagados en el servidor,
pero se cargan igual: `conocimiento.md`.)

## Las tarjetas

Tras la cabecera, tarjetas separadas por una línea con solo `+++`; la primera
línea de cada una dice su tipo entre corchetes:

| Marca (en este orden) | Cuántas | Dibujo |
|---|---|---|
| `[nori-apertura]` | 0 o 1, la primera (portada) | sí |
| `[pregunta]` | 0 o 1 | no |
| `[contenido]` | de 1 a 12 | sí |
| `[final]` | exactamente 1 | no |
| `[nori-cierre]` | 0 o 1, la última | no |

- Dibujo: `[contenido visual=nombre.svg]`; animación: `visual=… animacion=nombre.json`
  (solo con `visual`). Son nombres de fichero de la misma carpeta, nunca rutas.
- `### Antetítulo` (40) y `## Titular` (70), opcionales, solo arriba de un
  `[contenido]`, en ese orden, sin negrita. Son los únicos `#` admitidos.
- `[pregunta]`: un párrafo (200) y de 2 a 4 líneas `- Texto | Autor` (120 y 40),
  distintas, sin negrita; no tiene respuesta correcta; `| Autor` es opcional.
- «Cómo aplicarlo hoy»: párrafo de la final que empieza por
  `**Cómo aplicarlo hoy:**`; marca `aplicarHoy`.
- «De dónde sale»: también en la final, detrás, un párrafo que empieza por
  `**De dónde sale:**` y **todos los que le sigan** hasta el final de la tarjeta: qué viene
  de cada fuente, qué es nuestro (lo inventado para un dibujo) y los «ojo». El servidor no lo
  aparta: va dentro del texto de la final. La app no lo enseña con la idea, sino en «De
  dónde sale», encima de las fuentes (`TextoFinal`).
- Texto: párrafos, `**negrita**`, `*cursiva*`; nada de imágenes, enlaces ni HTML.
  Se guarda **tal cual**, con sus `##`, `###` y `- `: los interpreta la app.

## El SVG y la animación

SVG: 64 KB, raíz `<svg xmlns="http://www.w3.org/2000/svg">` con `viewBox`;
autocontenido y quieto: sin `script`, `style`, `foreignObject`, `image`, `a`,
`iframe`, `animate` ni parecidos; sin atributos `on…`; `href` y `url(…)` solo a
`#id`; sin `<!DOCTYPE>` ni `<?xml-stylesheet?>`. Se recorre el árbol (un rótulo
que diga «script» vale). Colores y letra en atributos, no en hojas de estilo.

Animación: Lottie en JSON, 256 KB, con `v`, `w`, `h`, `fr`, `ip`, `op`, `layers`;
20 segundos como mucho; sin imágenes (`assets` con `p` o `u`), sin expresiones
(`x` con texto) y sin capas de texto (`ty: 5`); solo capas `ty` 4, 1, 3 y 0.

**Lo que solo entiende la app.** Las marcas (`markers`) y estos dos campos de la raíz del
`.json` se guardan y se mandan tal cual: el servidor **no los comprueba**. Uno mal escrito
no da error ni aviso al importar, y solo se ve en la app: el juego no sale, o el sitio del
dibujo se queda vacío. Cómo los lee, en
`docs/funcionamiento/la-pildora.md` de `conocimiento_app_mobile` («Toque a toque»).

| En la raíz del `.json` | Qué hace |
|---|---|
| `markers`: `paso-1`, `paso-2`… | con tantos párrafos en la tarjeta como marcas, se cuenta toque a toque: un párrafo y su trozo de dibujo cada vez |
| `juego` | uno por tarjeta: en ese paso, el dibujo se toca o se arrastra, y salta a otro trozo de la misma animación |
| `dibujo` | la animación no trae el dibujo, sino cuál es: uno hecho con código que lleva la app |

- `juego`: `paso` (en cuál), `dice` (qué se puede hacer) y `luego` (lo que se dice después), y
  una de dos: `zonas`, una lista de `{"x0", "y0", "x1", "y1", "tramo", "nombre"}` (`tramo` es
  otra marca; `nombre`, lo que lee TalkBack: sin él la zona no se anuncia), o `dedo`,
  `{"tramo", "x0", "x1", "y0", "y", "en", "va"}`, para arrastrar. Las medidas son las de la
  animación.
- `dibujo`: `{"nombre": "moneda", "tarjeta": 1}`. **El `nombre` no se cambia nunca**: es lo que
  une la píldora con su código, que va en la app. Una versión que no lo lleve enseña la
  tarjeta con su `visual` quieto y todo el texto. El resto del fichero cumple lo de arriba como
  cualquier otro (alguna capa en `layers`, 20 segundos como mucho) y lleva sus marcas.
- Los dos son parte de la animación: si cambian, sube `version`.

Colores que la app cambia por los de cada identidad; cualquier otro es fijo:

| En el SVG | En la animación (`nm`) | Qué es |
|---|---|---|
| `currentColor` | `texto` | color del texto: líneas y letra |
| `#D9663F` | `acento` | acento de la rama |
| `#27C76F` | `exito` | acierto |

En la portada el fondo ya es el color de la rama: `currentColor` y colores
fijos, no el acento. Un relleno o trazo (`fl`, `st`) sin uno de esos `nm`, o un
degradado, se queda fijo y avisa.

## Qué es error y qué es aviso

**ERROR** (con uno solo no se carga nada): todo lo de las tablas que no se
cumple; códigos repetidos (diciendo los dos ficheros); carpeta de rama que no
está en `ramas.yaml`; carpeta de ruta sin `ruta.yaml`; `codigo` distinto del
nombre del fichero o la carpeta; dos píldoras con el mismo `NN`; fuente,
dibujo o animación que no existen; un `.md` de una ruta que no es `NN-nombre.md`;
falta `ramas.yaml`; la carpeta no existe; ninguna píldora `aprobada` (seguramente
no es la carpeta); todo lo que rechazan `LectorTarjetas`, `ValidadorSvg` y
`ValidadorAnimacion`.

**AVISO** (no para; las píldoras son abiertas): gancho de más de 15 palabras;
un número de retos que no es 3; cantidades y largos de las tarjetas; colores
fijos en una animación; un `.svg` o `.json` que no usa nadie; un fichero de otro
tipo en la carpeta de una ruta; un nivel que baja al avanzar el orden de la
ruta; una ruta sin píldoras.

**Borradores:** los `ERROR` de una píldora con `estado: borrador`, también los
de sus dibujos y animaciones, salen como `AVISO` (si los usa además una
aprobada, siguen siendo `ERROR`), salvo el YAML ilegible, el `codigo` repetido
(píldora, reto o ruta) y un `codigo` que falta o no es válido: sin él no se sabe
si el borrador ya está cargado, y el importador podría retirarlo por error.

## El comando `importar-contenido`

```bash
java -jar norday-server/target/norday-server-*.jar importar-contenido <carpeta> --simular
java -jar norday-server/target/norday-server-*.jar importar-contenido <carpeta>
```

Desde la carpeta del servicio, para que lea su configuración; en staging, con
`--spring.profiles.active=staging`. Los pasos en el servidor, en
`docs/despliegue.md`. Con `--simular` lo hace todo dentro de una transacción que
se deshace: es el ensayo, siempre primero.

- **Es otro proceso** (`ImportarContenido`), y el servidor puede seguir en
  marcha. No abre puerto, no pasa Flyway (con la base por detrás del jar,
  `validate` falla y no se importa) y no lanza los trabajos con hora: por eso
  `@EnableScheduling` está en `Programados`, con `@Profile`, y no en
  `NordayApplication`. **Un `@Scheduled` nuevo no necesita nada.**
- Esas propiedades van como argumentos y ganan a cualquier `application.properties`.
- Sale con **0** (bien), **1** (mal llamado, o han fallado la aplicación o la
  base) o **2** (el contenido tiene errores). Con 1 y 2 no se ha guardado nada.
- Los inicializadores de catálogo sí corren: se usa **el mismo jar** que el del
  servicio, nunca otro (uno viejo retiraría lo que no conoce).

## La importación (T-325)

`ImportadorContenido.importar(Path)` lee con `LectorContenido` y carga el
resultado; devuelve un `ResumenImportacion` (por cada tipo, cuántas creadas,
actualizadas, retiradas y sin cambios, más los avisos) y escribe su `texto()` en
el log: `Píldoras: 2 creadas, 1 actualizada, 0 retiradas, 9 sin cambios`. Se
lanza a mano, con el servidor en marcha y gente leyendo; el arranque normal
**nunca** importa.

- **Una transacción.** Nadie ve media importación; si algo falla no queda nada
  escrito y se puede repetir. Dos importaciones a la vez: los `codigo` son únicos
  en la base, la segunda falla entera.
- **Por `codigo`, nunca por id.** Crea lo nuevo, pone al día lo que cambia y
  **retira, no borra**: píldoras, retos, rutas, fuentes y ramas no se borran
  nunca. No toca `usuario_reto`, `respuesta_reto`, `lectura_pildora` ni
  `usuario_pildora`: el repaso de cada usuario sigue tal cual.
- **Lanzarlo dos veces con la misma carpeta no cambia nada**: la segunda dice
  «sin cambios» en todo y no reescribe ninguna fila (ni las tarjetas ni las
  opciones de los retos). Lo que no cambia no se toca.
- **Primero comprueba, luego escribe.** Junta todos los errores contra la base y
  los lanza juntos en una `ContenidoInvalidoException` antes de la primera
  escritura (la misma que usa el lector, con el fichero de cada problema):
  - Una píldora cargada y activa cuyo **texto** ha cambiado sin subir `version`,
    o cuya `version` es menor que la guardada aunque el texto sea igual. «Texto»
    es el título, el gancho, las tarjetas (tipo, texto, **dibujo y animación**,
    en orden) y los retos activos (código, inmediato, enunciado, opciones,
    correcta y explicación). Por eso **hay que subir `version` también cuando
    solo cambia un dibujo o una animación**. Nivel, orden, audio, fuentes,
    licencia y demás no son texto: se actualizan sin subirla. Una píldora
    retirada que vuelve no mira la versión.
  - Un reto cuyo `codigo` ya es de otra píldora de la base (aunque esa esté
    retirada).
- **Orden de escritura:** ramas, fuentes, rutas, píldoras (con su categoría,
  tarjetas, fuentes y autores), retos, lo que se retira y, al final, los logros de las
  medallas de cada subtema (`LogrosSubtemas.ponerCatalogoAlDia`).

### Qué pasa con cada estado

| En la carpeta | En la base |
|---|---|
| `aprobada` | se crea o se pone al día, con `activa = true` |
| `retirada` | si existe, `activa = false` y sus retos `activo = false`; no se toca nada más. Si no existe, nada |
| `borrador` (también con problemas) | **no se toca nada**: si estaba cargada sigue activa y como estaba. No se crea |
| no está (y no es borrador) | si estaba activa, se retira; las de `codigo` nulo no se tocan |

Al retirar una píldora se desactivan sus retos (salen de la bandeja); al volver,
se activan los que trae el fichero.

### Cómo se guarda

- **Rama** → `categoria_conocimiento`. Una rama que ya no está en `ramas.yaml`
  **se queda** (la tabla no tiene cómo desactivarla) y sale un aviso.
  **Fuente** → `fuente`; las que ya no están se quedan, sin aviso.
- **Ruta** → `temario`, con su rama. `activo` = tiene al menos una píldora que
  sigue activa tras la importación (un borrador ya cargado cuenta). Una ruta que
  nunca la ha tenido no se crea; una que ya no está en la carpeta, `activo = false`.
- **Píldora**: `contenido_completo` son las tarjetas de contenido y la final,
  unidas y sin sus `#` (ni la pregunta ni lo de Nori); `libro_origen` es
  «autor, título» de su primera fuente; una sola `pildora_categoria`, la de su
  rama, principal. Las tarjetas se guardan **tal cual**, con `##` y `- `.
- **Tarjetas, fuentes, autores y categoría**: solo si algo ha cambiado se borran
  todas las de la píldora, se hace `flush` y se insertan (Hibernate inserta antes
  de borrar y saltaría el `UNIQUE`). Con la categoría, igual: en producción hay un
  `UNIQUE (pildora_id, categoria_id)` que la base de los tests **no** tiene, y
  ningún test avisaría.
- **Reto** por `codigo`: se actualiza **la misma fila** (el repaso de cada usuario
  sigue apuntando a ella), también si cambia el número de opciones. Los nuevos se
  insertan en el orden del fichero: por él vuelven a los 1, 7 y 21 días. Los de la
  píldora que ya no están en el fichero, `activo = false`.
- **Un reto que cambia de `codigo`**: el viejo se retira y el nuevo es otro reto;
  lo ven quienes lean la píldora desde entonces. Quien ya la había leído conserva
  su repaso del viejo, que sale de la bandeja, y no recibe el nuevo. Si es el
  inmediato, a quien ya había contestado el de antes la píldora le sigue saliendo
  hecha, porque cuenta cualquier inmediato suyo contestado, también el retirado.
