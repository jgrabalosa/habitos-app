# Catálogos: siembra, compartidos, retirados e identidad

Movido desde `CLAUDE.md` (T-005a). Para el catálogo de la tienda en sí, ver
«Catálogo de productos» en `docs/Logicas/03-calculos-y-logica.md`.

## Siembra de catálogos

Cada módulo siembra lo suyo con su propio `CommandLineRunner`:
`CategoriasInitializer`, `LogrosHabitosInitializer` y
`ProductosHabitosInitializer` (habitos; este último, la `PAUSA_HABITO` de la
tienda, con `origenApp = habitos`), `LogrosEnfoqueInitializer` (enfoque: los
21 logros de Norday Focus, con `origenApp = enfoque`),
`LogrosConocimientoInitializer` (conocimiento, T-322: los 26 logros `CONO_*`,
con `origenApp = conocimiento`; sin él los retiraría el siguiente
arranque; además de la serie, pone al día `activo` según `InterruptorRetos`:
los diez de retos, inactivos con los retos apagados) y
`CatalogoGamificacionInitializer` (gamificacion; también las cuatro prendas
de Nori, genéricas, con su colección, la versión mínima del core y su
oferta: ver «Catálogo de productos» en `docs/Logicas/03`) y las cinco comidas
nuevas (T-078, lista `COMIDAS`, versión mínima `0.65.0`). Las comidas de
temporada (chocolate, turrón) llevan oferta con el mismo criterio que las
prendas, desde un método propio (`inicializarComidas`); las demás no llevan
oferta y se venden siempre. Cambiar el nombre de un producto que ya existe
exige migración (el initializer no toca lo creado): V37 con `COMIDA_BASICA`.

Los logros `CONO_SUBTEMA_…` (las medallas de los subtemas, T-387) no están en
ningún array: los pone y los retira `LogrosSubtemas`, y ningún otro
inicializador los toca.

La comprobación de idempotencia de logros y productos es **por código,
fila a fila** (`findByCodigo(...) != null` → saltar), no una guarda
todo-o-nada sobre la tabla entera: el catálogo de logros lo siembran dos
módulos distintos, y una guarda global haría que el segundo en arrancar no
sembrara nada.

## Series de logros (T-121b)

`logro.serie`, `escalon` y `medalla` (V47) los llenan los initializers de cada
app con un mapa `código → {serie, escalón, medalla}` (`SERIES`). **En cada
arranque**, si un logro que ya existe no coincide, se corrigen esas tres
columnas y **solo esas** (nombre, puntos, etc. no se tocan). Lo que no está en
el mapa queda suelto, con las tres a `null`. Medallas: `BRONCE`, `PLATA`, `ORO`,
`DIAMANTE`. El escalón es el número del código; en `RITMO`, 1, 2 y 3.

| Serie | App | Logros | Medallas |
|---|---|---|---|
| `DIAS_HABITO` | habitos | `RACHA_3`, `_7` · `_10`…`_30` · `_35`…`_100` · `_150`…`_300`, `_365` | BRONCE · PLATA · ORO · DIAMANTE |
| `REGISTROS` | habitos | `_100`, `_500`, `_1000` | BRONCE, PLATA, ORO |
| `HABITOS_ACTIVOS`, `CATEGORIAS` | habitos | `_3`, `_5` | BRONCE, PLATA |
| `RITMO` | habitos | `RITMO_BUENO`, `_FUERTE`, `_IMPARABLE` | BRONCE, PLATA, ORO |
| `ENFOQUE_DIAS`, `ENFOQUE_HORAS` | enfoque | 4 escalones | BRONCE…DIAMANTE |
| `ENFOQUE_SEGUIDOS` | enfoque | `ENFOQUE_RACHA_3`, `_7`, `_30` | BRONCE, PLATA, ORO |
| `ENFOQUE_SESION` | enfoque | `_60`, `_120` | BRONCE, PLATA |
| `CONO_MEMORIA` | conocimiento | `_10`, `_25`, `_40` | BRONCE, PLATA, ORO |
| `CONO_ACIERTOS` | conocimiento | `CONO_50_ACIERTOS`, `CONO_150_…`, `CONO_300_…` | BRONCE, PLATA, ORO |
| `CONO_RACHA` | conocimiento | `_3`, `_7`, `_30` | BRONCE, PLATA, ORO |
| `CONO_DIAS` | conocimiento | `_15`, `_40`, `_100` | BRONCE, PLATA, ORO |
| `CONO_PILDORAS` | conocimiento | `_10`, `_20`, `_30` | BRONCE, PLATA, ORO |
| `CONO_RUTAS` | conocimiento | `_1`, `_3` | BRONCE, PLATA |
| `CONO_SUBTEMA_<id>`, una por subtema | conocimiento | un cuarto, la mitad, tres cuartos y todas sus píldoras | BRONCE…DIAMANTE |

El nombre de cada serie lo pone el core (`LogrosScreen`): una serie que no conoce solo sale en «Tus
series» si el servidor manda su `nombre` (core `v0.75.0` o más); si no, sus logros se quedan en
«Por conseguir», sueltos. Las seis `CONO_*` fijas necesitan el core `v0.74.0` o más; las de los
subtemas, el `v0.75.0`.

`SeriesLogrosTest` cuenta los logros de cada serie: un escalón nuevo sin serie
se nota ahí.

**Cuatro logros nuevos** (`RACHA_150`, `_200`, `_250`, `_300`): categoría
`Constancia`, nivel `Dificil`, 250 monedas (provisional hasta la auditoría).
Los `RACHA_n` cuentan **días hechos de un mismo hábito**, no rachas; los
escalones están en `DIAS_HECHOS_CON_LOGRO` de `LogrosHabitosService`. Quien ya
pase de 150 días con un hábito los recibe la próxima vez que lo complete.

**Catálogo por usuario:** `GET /api/gamificacion/logros/catalogo/usuario/{usuarioId}`
(solo el propio usuario; otro, 403). Logros activos con `origenApp = null` o de
alguna app de `usuario_app` del usuario, con todos sus campos. Sin filas en
`usuario_app`, los compartidos y los de `habitos`. `/logros/catalogo` no cambia.

## Progreso de las series (T-121c)

`GET /api/gamificacion/logros/progreso/{usuarioId}` (solo el propio usuario;
otro, 403) dice por dónde va el usuario en cada serie, para pintar «te faltan N
para la plata» bajo cada medalla. Solo lee y no guarda nada: se calcula al
pedirlo. Una entrada por serie de las apps de `usuario_app` del usuario (sin
filas, `habitos`), en el orden de `AppNorday.ORDEN` (`habitos`, `conocimiento`, `enfoque`), cada una
en el orden de la tabla de arriba:

```json
{"serie": "DIAS_HABITO", "nombre": null, "app": "habitos", "valor": 42, "medalla": "ORO",
 "siguiente": {"codigo": "RACHA_45", "escalon": 45, "medalla": "ORO", "faltan": 3}}
```

- `nombre`: solo en las series que salen del contenido (las de los subtemas de Conocimiento);
  `null` en las demás, que el core ya sabe nombrar.
- `valor`: lo da el puerto de la app (`ProgresoSeriesPort`, ver
  `paquetes-y-modulos.md`).
- `medalla`: la del escalón más alto **que el usuario tiene conseguido**
  (`usuario_logro`); `null` si ninguno. Puede tener un logro aunque su valor de
  hoy sea menor (los hábitos activos bajan).
- `siguiente`: el primer escalón de la serie que **no** tiene conseguido (aunque
  su valor ya lo alcance: `faltan` es 0 hasta que se otorgue); `null` si los
  tiene todos. `faltan = max(escalon − valor, 0)`; en `RITMO` es `null`.

De dónde sale cada `valor` (las cuentas son métodos compartidos con el
otorgado, así que no pueden contar distinto):

| Serie | Valor | Cuenta compartida |
|---|---|---|
| `DIAS_HABITO` | días hechos del hábito que más lleva (todos los del usuario) | `LogrosHabitosService.diasHechosDe` |
| `REGISTROS` | registros completados en total | `LogrosHabitosService.totalRegistros` |
| `HABITOS_ACTIVOS` | hábitos activos | `IHabitoDAO.findActivos` |
| `CATEGORIAS` | categorías distintas de los activos | `LogrosHabitosService.categoriasDistintas` |
| `RITMO` | mejor nivel de un hábito activo: 0 ninguno, 1 «Buen ritmo», 2 «Gran ritmo», 3 «Imparable» | `CalculoRitmo.escalonDeRitmo`; se lee con `ritmosLeidosSinEscribir` |
| `ENFOQUE_DIAS` | días con sesión que cuenta | `LogrosEnfoqueService.diasConSesion` |
| `ENFOQUE_HORAS` | minutos totales / 60 | `LogrosEnfoqueService.horasTotales` |
| `ENFOQUE_SEGUIDOS` | `rachaHasta` de hoy (en su zona) | `LogrosEnfoqueService.rachaHasta` |
| `ENFOQUE_SESION` | mayor `duracion_objetivo_min` de sus sesiones COMPLETADA; 0 si ninguna | `LogrosEnfoqueService.sesionMasLarga` |
| `CONO_MEMORIA`, `CONO_ACIERTOS` | retos recordados y aciertos; con los retos apagados no salen | `LogrosConocimientoService.respuestasDe` |
| `CONO_RACHA` | la racha de hoy (el logro se da con la mejor) | `CalculoRacha.calcular` |
| `CONO_DIAS` | días distintos con actividad | `LogrosConocimientoService.hasta` |
| `CONO_PILDORAS` | píldoras hechas | `PildorasHechasService.progreso` |
| `CONO_RUTAS` | rutas enteras; baja si a una le llegan píldoras | `LogrosConocimientoService.rutasCompletas` |
| `CONO_SUBTEMA_<id>` | píldoras leídas del subtema | `SubtemasService.de` |

`ENFOQUE_SEGUIDOS` termina hoy, como al otorgar termina en el día de la sesión
nueva: quien hoy aún no ha hecho ninguna sesión ve 0.

## Los fondos de la casa de Nori

T-067a. Un fondo es una pieza del cuarto que se pinta detrás de Nori. **Hoy no
hay ninguno** (T-111d, 2-dic-2026): el cielo lo pone la hora del día, y
`FONDO_ATARDECER` y `FONDO_LLUVIA` salieron de `FONDOS`, que ahora es
`List.of()`. El arranque los puso `activo=false`; quien los compró los
conserva en el inventario, sin ponerlos (la V46 les quitó lo puesto).

Se conservan el record `Fondo`, `inicializarFondos` y su sitio en
`codigosVigentes`. **Techo, pared y suelo no son fondos** (T-112a): son objetos
de `OBJETOS`, cada uno con su casilla (`techo`, `pared`, `suelo`), como la cama.
`FONDOS` sigue vacía.

## Los objetos del cuarto de Nori

T-068a, casillas de T-111d (V46), arte de T-112a. La casa de Nori es un cuarto
con casillas (decidido por Quim el 2-dic-2026). Un objeto se coloca en una
casilla, que es su `producto.categoria`, escrita en minúscula exactamente como
en `assets/cuarto/casillas_nori_v1.json` del core. Tienen productos `techo`,
`pared`, `suelo`, `ventana`, `cortina`, `cama`, `libreria`, `lampara_techo`,
`alfombra`, `mesilla`, `despertador`, `sillon` y `lampara_leer`; `planta`, de
momento, no. Los sitios viejos (`Suelo`, `Izquierda`, `Rincon`, `Arriba`) y los
fondos (`Fondo`) ya no existen. Los objetos están en la lista `OBJETOS` de
`CatalogoGamificacionInitializer` (método `inicializarObjetos`). Son 22, con
precios provisionales hasta la revisión final de la economía:

- **La básica** (colección `CASA`, 0 puntos): es **de serie**. El core consigue
  sola cada pieza que le falte al abrir el cuarto y la pone si la casilla está
  vacía, como la alfombra de regalo. La alfombra básica es la de siempre,
  `OBJETO_ALFOMBRA_REDONDA`.
- **Brote** (colección `BROTE`): se compra.

| Código | Nombre | Casilla | Colección | Puntos |
|---|---|---|---|---|
| `OBJETO_ALFOMBRA_REDONDA` | Alfombra redonda | alfombra | CASA | 0 |
| `OBJETO_TECHO_BASICA` | Techo sencillo | techo | CASA | 0 |
| `OBJETO_PARED_BASICA` | Pared sencilla | pared | CASA | 0 |
| `OBJETO_SUELO_BASICA` | Suelo sencillo | suelo | CASA | 0 |
| `OBJETO_VENTANA_BASICA` | Ventana sencilla | ventana | CASA | 0 |
| `OBJETO_CORTINA_BASICA` | Cortinas de lino | cortina | CASA | 0 |
| `OBJETO_CAMA_BASICA` | Cama sencilla | cama | CASA | 0 |
| `OBJETO_LIBRERIA_BASICA` | Librería sencilla | libreria | CASA | 0 |
| `OBJETO_LAMPARA_TECHO_BASICA` | Lámpara de techo sencilla | lampara_techo | CASA | 0 |
| `OBJETO_DESPERTADOR_BROTE` | Despertador Brote | despertador | BROTE | 250 |
| `OBJETO_TECHO_BROTE` | Techo Brote | techo | BROTE | 300 |
| `OBJETO_LAMPARA_TECHO_BROTE` | Lámpara de techo Brote | lampara_techo | BROTE | 300 |
| `OBJETO_ALFOMBRA_BROTE` | Alfombra de hojas | alfombra | BROTE | 300 |
| `OBJETO_MESILLA_BROTE` | Mesilla Brote | mesilla | BROTE | 350 |
| `OBJETO_CORTINA_BROTE` | Cortinas Brote | cortina | BROTE | 350 |
| `OBJETO_PARED_BROTE` | Pared Brote | pared | BROTE | 400 |
| `OBJETO_SUELO_BROTE` | Suelo Brote | suelo | BROTE | 400 |
| `OBJETO_VENTANA_BROTE` | Ventana Brote | ventana | BROTE | 400 |
| `OBJETO_LAMPARA_LEER_BROTE` | Lámpara de leer Brote | lampara_leer | BROTE | 400 |
| `OBJETO_CAMA_BROTE` | Cama Brote | cama | BROTE | 600 |
| `OBJETO_LIBRERIA_BROTE` | Librería Brote | libreria | BROTE | 700 |
| `OBJETO_SILLON_BROTE` | Sillón Brote | sillon | BROTE | 700 |

Ninguno lleva oferta: se venden siempre.

**Retirados el 2-dic-2026 (T-112a):** `OBJETO_ESTERA_HOJAS`, `OBJETO_MONSTERA`,
`OBJETO_GIRASOL`, `OBJETO_BONSAI` y `OBJETO_LAMPARA_PIE`, sustituidos por la
primera tanda de arte. Igual que los de T-111d: `activo=false` al arrancar y
quien los tiene los conserva. El tope de seguridad no salta: 5 candidatos,
muy por debajo de los códigos vigentes.

**Retirados el 2-dic-2026 (T-111d):** `OBJETO_COJIN_GRANDE`,
`OBJETO_PILA_LIBROS`, `OBJETO_FAROLILLO`, `OBJETO_BANDERINES` y
`OBJETO_LUCES_INVIERNO` (más los dos fondos: siete en total). Se quedaron sin
casilla en el cuarto. Al salir de las listas, el arranque los pone
`activo=false`; quien los tiene los conserva en el inventario, no puestos. El
tope de seguridad de la retirada no salta: 7 candidatos frente a 19 códigos
vigentes. Para reactivarlos, ver «Reactivar algo retirado» en la cabecera de la
clase.

**La V46** (`V46__casillas_cuarto.sql`) lleva el catálogo y lo puesto a las
casillas nuevas, sin borrar nada de `usuario_producto` (solo cambia `equipado`)
y se puede ejecutar dos veces. Por orden: (1-2) quien tiene una planta en
`Izquierda` y el bonsái en `Rincon` se queda con la de `Izquierda`, el bonsái
pasa a no puesto; (3-4) lo puesto en `Arriba` y `Fondo`, el cojín en `Suelo` y
los libros y el farolillo en `Rincon` deja de estar puesto; (5) las filas de
`usuario_equipado` pasan a su casilla (`Suelo`→`alfombra`,
`Izquierda`→`planta` o `lampara_leer`, `Rincon`→`planta`); (6) `producto.categoria`
de los seis. Los retirados conservan su categoría vieja. Al terminar no queda
ninguna fila de `usuario_equipado` en un sitio viejo.

- Son `EQUIPABLE`, genéricos (`origenApp = null`) y en la lista de vigentes
  (`codigosVigentes`), así que el arranque no los retira. Los códigos y las
  casillas tienen que coincidir con el core.
- Se crean una vez, por código. Lo que ya existe no se toca.
- Solo los ve y los compra un core `0.65.0` o más (`VERSION_CORE_CASA`).

**La alfombra de regalo.** Al elegir identidad en el onboarding, un core
`0.65.0` o más recibe `OBJETO_ALFOMBRA_REDONDA` ya puesta en la casilla `alfombra`, con su
movimiento `REGALO` («Alfombra de bienvenida»). Va en
`ProductoService.otorgarIdentidadElegida(usuario, productoId, versionCore)`,
después de la comida, con las mismas reglas: nunca tumba la elección, no usa
`otorgarProducto` y avisa en el log si la alfombra no está activa. Sin la
cabecera `X-Norday-Core` (o con un core anterior) no se regala: la APK vieja no
sabe pintarla, y el inventario no se filtra por core, así que sin esa
comprobación recibiría una alfombra invisible. El core nuevo la conseguirá al
abrir la casa (T-068b). La versión llega por `elegirIdentidad` y no por
`asegurarIdentidad`, que no regala a quien no ha visto el onboarding.

## El recetario

T-108a. Un librito con cada comida que Nori ha probado, cuándo fue la primera
vez y cuántas veces se la ha comido; lo no probado sale en silueta (lo pinta el
core). **Nunca obliga a nada:** sin rachas ni castigos.

- **La tabla `comida_probada`** (V45): `usuario_id`, `producto_id`, `primera_vez`
  (con zona), `veces` (por defecto 1); clave primaria `(usuario_id, producto_id)`.
  Entidad `ComidaProbada` y `IComidaProbadaDAO` en el motor.
- **Cuándo se apunta:** en `ProductoService.usarProducto`, después de dar la XP y
  en la misma transacción. Primera vez: fila nueva con `primera_vez` = ahora; si
  no, `veces + 1`. La respuesta añade `primeraVez` (`true`/`false`); lo demás no
  cambia. La cuarta comida del día (409) no apunta nada.
- **Los logros** (categoría `Mascota`, en el array `LOGROS`): `RECETARIO_3`
  («Paladar curioso», 3 comidas distintas, Fácil, 50) y `RECETARIO_COMPLETO`
  («Recetario completo», Medio, 100), cuando lo probado cubre todas las comidas
  **a la venta hoy** (productos activos `COMIDA_…` sin ofertas o con una que
  incluye hoy, en UTC como el catálogo; sin mirar versión). **Las de temporada
  fuera de su temporada no cuentan** (Quim, 12-dic, auditoría de la economía:
  quien empieza en marzo no espera al invierno para completarlo). Se dan con
  `otorgarSiNoTiene`; si llega una comida nueva, a quien ya lo tenía no se le
  quita.
- **`GET /api/gamificacion/recetario/{usuarioId}`**, solo el propio usuario, con
  `X-Norday-Core` (y `X-Norday-App`, opcional) como el catálogo. Lista, en orden
  del catálogo, cada comida `COMIDA_…` activa cuya versión mínima alcanza el core
  (esté a la venta o no) más las que el usuario ya probó aunque su core no las
  vea: `codigo`, `nombre`, `probada`, `primeraVez` (`null` si no), `veces` (`0`
  si no) y `aLaVenta` (si hoy sale en `catalogoConOfertas` para ese cliente).
- **La V45 y las bayas:** quien alimentó alguna vez a Nori (`mascota` con
  `fecha_ultima_comida`) recibe una fila de `COMIDA_BASICA` con `primera_vez` = ese
  día a las 00:00 UTC y `veces` = 1: antes era la única comida que existía.
- **Datos del usuario:** `LimpiadorGamificacion` borra sus filas (antes de lo que
  dependa del usuario) y `ExportadorGamificacion` añade la sección `recetario`
  (código, primera vez y veces).

## Catálogos compartidos

Los catálogos de logros y productos distinguen a qué app pertenecen con el
campo `origenApp` de `Logro` y `Producto`. Ya no es un plan a futuro: está
en producción y es carga estructural.

⚠️ **Invariante crítico.** `CatalogoGamificacionInitializer` recorre en cada
arranque todo `logroDAO.findAll()` y retira los que tengan
`origenApp = null`, sigan activos y no aparezcan en su propia lista
`LOGROS`. Es decir: **sembrar un logro genérico y registrarlo en esa lista
son la misma acción.** Un initializer aparte que cree logros con
`origenApp = null` es una bomba de relojería, porque el siguiente arranque
los dará por retirados. Vale igual para productos.

Hay un tope de seguridad: si los candidatos a retirada superan en número a
los códigos vigentes, no se toca nada y se avisa por log. Está pensado
justo para cazar a otro módulo sembrando sin `origenApp`.

El saldo de puntos (UsuarioMoneda) es único y compartido entre todas las
apps del ecosistema — no crear muros entre apps.

## Fecha de alta del producto

`Producto.fechaAlta` (`fecha_alta`, `DATE`, V36) se pone sola al crear el
producto: un `@PrePersist` la fija a `LocalDate.now(ZoneOffset.UTC)` si está
vacía. Un producto que ya existe no se toca: **NULL significa «de antes de que
existiera el campo»**, nunca cuenta como novedad, y ni la migración ni los
initializers rellenan nada. Sale en el catálogo
(`GET /api/gamificacion/productos/catalogo`) como `"2026-11-27"` o `null`. Sirve
para las «novedades» de la tienda (alta hace 30 días o menos), que calculará el
core; el backend solo guarda y devuelve la fecha.

## Lo retirado del catálogo

Retirado no es borrado: si la fila ya existía, queda en la BD con
`activo = false` y el cliente deja de recibirla. Cada retirada está
comentada en su initializer con fecha y motivo.

| Código | Retirado | Motivo |
|---|---|---|
| `ESCUDO_RACHA` | 24-ago-2026 | Se vendía sin estar implementado (migración V6) |
| `INTERACCION_RESENA` | 24-ago-2026 | Premiar la reseña va contra la política de Google Play (V7). El diálogo de reseña sigue en la app; sólo se quita la recompensa |
| `TEMA_ALBA` | 6-sep-2026 | Se sale a Google Play con tres identidades: Profundidad, Neotokyo+ y Dulce |
| Los diez `AVATAR_*` | 15-sep-2026 | No encajaban con la app. El esqueleto sigue en `norday_flutter_core` |
| `IDENTIDAD_ALBA` | 17-sep-2026 | Inalcanzable sin `TEMA_ALBA` |

Para retirar un logro o producto genérico basta con sacarlo del array de
`CatalogoGamificacionInitializer`: el siguiente arranque lo desactiva.

**Reactivar no es simétrico.** Descomentar la fila no basta si ya existe en
la BD con `activo = false`: `findByCodigo(...) != null` salta la creación y
hace falta un `UPDATE` manual o una migración nueva. `ESCUDO_RACHA` e
`INTERACCION_RESENA` los desactivó una migración (V6 y V7): nunca editar
una migración ya aplicada, porque Flyway rechaza el cambio de checksum.
Antes de reactivar, comprobar en la BD si la fila existe. A 24-sep-2026 no
existe ninguna de las retiradas, ni en producción ni en staging: las BD se
reiniciaron después de retirarlas, así que hoy bastaría con descomentar.

**Cambiar el precio de algo que ya existe es una migración y el initializer
a la vez** (y, si el producto tiene ofertas, también la fila de `oferta`, que
es el precio al que se cobra). El initializer no toca filas existentes, así que
solo sirve para las bases nuevas; la migración pone al día las que ya tienen
datos. La migración lleva el precio viejo en el `WHERE`: si alguien lo cambió a
mano, no se pisa. Ejemplo: `V34__precios_tienda.sql`, que se prueba ejecutando
su SQL desde `PreciosTiendaTest`.

## Elección de identidad en el onboarding

El usuario elige identidad (tema visual) la primera vez que entra:
`POST /api/gamificacion/identidad/elegir/{usuarioId}/{productoId}` →
`otorgarIdentidadElegida`, que otorga **y** equipa en un solo paso.

**No reutilizar `otorgarProducto` para esto.** Su guarda solo impide repetir
el *mismo* producto: llamándola cuatro veces con códigos distintos se
conseguían las cuatro identidades gratis (4000 monedas). La guarda correcta
es "¿ya tiene *alguna* de categoría Tema?", y para eso está
`poseeAlgunoDeCategoria` en el DAO.

`asegurarIdentidad` es la red de seguridad: si un usuario llega sin ninguna
identidad, le otorga `TEMA_PROFUNDIDAD`.

**Se llama desde el controlador, nunca desde el servicio.** Dentro de
`loginConGoogle`, que es `@Transactional`, una excepción marcaría la
transacción como rollback-only y el commit reventaría después con
`UnexpectedRollbackException`: el usuario recibiría un 401 de Google por un
fallo de identidad. Cualquier red de seguridad que se añada en el futuro
tiene el mismo problema y la misma solución.

Tiene una **ventana de gracia de 24h** desde el alta, para que no dispare
durante el onboarding y le robe la elección al usuario.
