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
filas, `habitos`), primero las de `habitos` y luego las de `enfoque`, cada una
en el orden de la tabla de arriba:

```json
{"serie": "DIAS_HABITO", "app": "habitos", "valor": 42, "medalla": "ORO",
 "siguiente": {"codigo": "RACHA_45", "escalon": 45, "medalla": "ORO", "faltan": 3}}
```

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

`ENFOQUE_SEGUIDOS` termina hoy, como al otorgar termina en el día de la sesión
nueva: quien hoy aún no ha hecho ninguna sesión ve 0.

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
