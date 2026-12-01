# Catálogos: siembra, compartidos, retirados e identidad

Movido desde `CLAUDE.md` (T-005a). Para el catálogo de la tienda en sí, ver
«Catálogo de productos» en `docs/Logicas/03-calculos-y-logica.md`.

## Siembra de catálogos

Cada módulo siembra lo suyo con su propio `CommandLineRunner`:
`CategoriasInitializer`, `LogrosHabitosInitializer` y
`ProductosHabitosInitializer` (habitos; este último, la `PAUSA_HABITO` de la
tienda, con `origenApp = habitos`), `LogrosEnfoqueInitializer` (enfoque: los
21 logros de Norday Focus, con `origenApp = enfoque`) y
`CatalogoGamificacionInitializer` (gamificacion; también las cuatro prendas
de Nori, genéricas, con su colección, la versión mínima del core y su
oferta: ver «Catálogo de productos» en `docs/Logicas/03`) y las cinco comidas
nuevas (T-078, lista `COMIDAS`, versión mínima `0.65.0`). Las comidas de
temporada (chocolate, turrón) llevan oferta con el mismo criterio que las
prendas, desde un método propio (`inicializarComidas`); las demás no llevan
oferta y se venden siempre. Cambiar el nombre de un producto que ya existe
exige migración (el initializer no toca lo creado): V37 con `COMIDA_BASICA`.

La comprobación de idempotencia de logros y productos es **por código,
fila a fila** (`findByCodigo(...) != null` → saltar), no una guarda
todo-o-nada sobre la tabla entera: el catálogo de logros lo siembran dos
módulos distintos, y una guarda global haría que el segundo en arrancar no
sembrara nada.

## Los fondos de la casa de Nori

T-067a. Un fondo es el momento del cielo que se pinta detrás de la casa de
Nori. Hoy hay dos, en la lista `FONDOS` de `CatalogoGamificacionInitializer`
(método `inicializarFondos`, junto a las comidas):

- `FONDO_ATARDECER` («Atardecer») y `FONDO_LLUVIA` («Lluvia»). Los códigos
  tienen que coincidir con los del core (`lib/theme/casa_nori.dart`).
- Son `EQUIPABLE`, categoría `Fondo` (un sitio más, como `Cabeza` o `Cuerpo`:
  una sola cosa puesta por sitio, `usuario_equipado`), colección `CASA`,
  genéricos (`origenApp = null`) y están en la lista de vigentes, así que el
  arranque no los retira.
- **Sin oferta**: se venden siempre, a 1000 puntos, como los temas.
- Solo los ve y los compra un core `0.65.0` o más (`VERSION_CORE_CASA`, el
  mismo que las comidas): uno anterior no los trae en el catálogo.
- **Noche es lo de serie y no es un producto**: sin fondo puesto, la casa
  está de noche. Desequipar el fondo vuelve a ella.
- Equipar y desequipar usan los endpoints de siempre; poner un fondo no toca
  las prendas puestas.

## Los objetos de la casa de Nori

T-068a. Un objeto es algo que se coloca en uno de los cuatro sitios de la casa
(Suelo, Izquierda, Rincon, Arriba; el hueco de la derecha queda para una
estantería que llegará más adelante). En la lista `OBJETOS` de
`CatalogoGamificacionInitializer` (método `inicializarObjetos`, después de
los fondos). Son once, provisionales hasta tener el arte:

| Código | Nombre | Sitio | Colección | Puntos | Oferta |
|---|---|---|---|---|---|
| `OBJETO_ALFOMBRA_REDONDA` | Alfombra redonda | Suelo | CASA | 0 | sin oferta |
| `OBJETO_COJIN_GRANDE` | Cojín grande | Suelo | CASA | 300 | sin oferta |
| `OBJETO_ESTERA_HOJAS` | Estera de hojas | Suelo | CASA | 300 | sin oferta |
| `OBJETO_MONSTERA` | Monstera en maceta | Izquierda | CASA | 500 | sin oferta |
| `OBJETO_BONSAI` | Bonsái | Rincon | CASA | 750 | sin oferta |
| `OBJETO_GIRASOL` | Girasol en maceta | Izquierda | CASA | 300 | sin oferta |
| `OBJETO_LAMPARA_PIE` | Lámpara de pie | Izquierda | CASA | 750 | sin oferta |
| `OBJETO_PILA_LIBROS` | Pila de libros | Rincon | CASA | 300 | sin oferta |
| `OBJETO_FAROLILLO` | Farolillo | Rincon | CASA | 500 | sin oferta |
| `OBJETO_BANDERINES` | Banderines | Arriba | CASA | 500 | sin oferta |
| `OBJETO_LUCES_INVIERNO` | Luces de invierno | Arriba | INVIERNO_2026 | 400 | hasta el 2027-02-28 |

- Son `EQUIPABLE`, con la categoría de su sitio, genéricos (`origenApp = null`)
  y en la lista de vigentes (`codigosVigentes`), así que el arranque no los
  retira. Los códigos y los sitios tienen que coincidir con el core
  (`lib/theme/casa_nori.dart`).
- Se crean una vez, por código. Lo que ya existe no se toca, salvo la oferta de
  las luces si no tiene ninguna: recibe la de las prendas (inicio el día
  anterior en UTC, o el propio `hasta` si ya ha pasado).
- Solo los ve y los compra un core `0.65.0` o más (`VERSION_CORE_CASA`).

**La alfombra de regalo.** Al elegir identidad en el onboarding, un core
`0.65.0` o más recibe `OBJETO_ALFOMBRA_REDONDA` ya puesta en `Suelo`, con su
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
  activas del catálogo (productos activos `COMIDA_…`, sin mirar versión ni
  ofertas). Se dan con `otorgarSiNoTiene`; si llega una comida nueva, a quien ya
  lo tenía no se le quita.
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
