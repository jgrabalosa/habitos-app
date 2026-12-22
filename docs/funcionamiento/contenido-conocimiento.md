# Contenido de Norday Conocimiento: la carpeta y su validación

T-324. El contenido (ramas, rutas, píldoras y retos) se escribe en ficheros de
texto en otro repositorio. Esta pieza **lee la carpeta y la valida entera**, sin
tocar la base de datos; cargarla es otra tarea (T-325). No hay endpoint ni
comando: `LectorContenido.leer(Path)` se llama desde Java, a mano y pocas veces
(staging primero, luego producción). Es solo lectura: repetirlo o lanzarlo dos
veces a la vez da lo mismo.

Código en `com.norday.conocimiento.contenido`. Un ejemplo completo que se lee
sin errores ni avisos: `conocimiento/src/test/resources/contenido-ejemplo/`.

## Qué devuelve

- `ContenidoLeido(ramas, fuentes, rutas, pildoras, avisos)`: `record` sin JPA,
  listas nunca null, lo opcional que falta es null.
- Con algún `ERROR`, `ContenidoInvalidoException`: lleva **todos** los
  `Problema` (errores y avisos, errores primero), uno por línea en el mensaje.
- `Problema(gravedad, fichero, campo, mensaje)`; `toString`:
  `ERROR rutas/cocina/pan/01-x.md · retos[1].correcta · tiene que estar entre 0 y 2`.
  `fichero` es relativo a la carpeta y con `/`; `campo` es null si es el fichero
  entero. Son textos para quien publica, no van a los bundles.
- Ficheros siempre en orden alfabético: la salida no cambia entre máquinas.
- Un **borrador** con algún error no entra en `pildoras` (podrían faltarle
  campos); uno sin errores, sí. Cargarlo o no es cosa de T-325.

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
| `version` | sí | entero desde 1; sube cuando cambia texto, dibujo o animación |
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
después de leer: **el orden importa**.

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
aprobada, siguen siendo `ERROR`), salvo el YAML ilegible y el `codigo` repetido
(píldora, reto o ruta).
