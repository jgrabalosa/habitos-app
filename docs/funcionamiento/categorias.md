# Categorías de Norday: contrato de `/api/categorias`

(T-031a; **comunes a las apps desde la V50, D-122**.) Es el código de
`CategoriaController` y `CategoriaService`, **del motor** (`com.norday.core`;
antes, del módulo `habitos`). Las mismas rutas y el mismo DTO de siempre: la
app de Habits no notó el cambio.

Las categorías son de dos clases: **globales** (catálogo sembrado por
`CategoriasInitializer`, de `habitos`, con `codigo`, sin creador) y **propias**
(las crea el usuario, sin `codigo`, con creador). Un hábito usa como mucho una
(`habito.tipo_id`, FK `FK_habito_categoria`) o ninguna, y una sesión de Focus
también (`sesion_enfoque.categoria_ref`; ver `focus-destino-minutos.md`).

**Quién la usa, el motor no lo sabe:** lo avisa por el puerto
`OyenteCategorias` (`alCrear`, `alArchivar`, `alBorrar`, `alReasignar`), que
implementan `OyenteCategoriasHabitos` y `OyenteCategoriasEnfoque`.

## Qué sale: `CategoriaDTO`

`categoriaId`, `codigo`, `nombre`, `descripcion`, `color`, `icono`, `esGlobal`
y `orden`. Son las claves que salían cuando el endpoint devolvía la entidad,
menos `creador` (el `Usuario` entero): la app ya instalada no nota el cambio.
**Los endpoints devuelven DTO, nunca la entidad con sus relaciones.**

## Qué entra: `CategoriaEntradaDTO`

Solo dos campos; lo demás que llegue en el cuerpo (código, color, creador,
`esGlobal`, orden...) se ignora.

- `nombre`: obligatorio; se recortan los espacios; de 2 a 30 caracteres.
- `icono`: opcional; `null`, o de 1 a 16 caracteres (un emoji puede ocupar
  varios; se cuentan caracteres Unicode, no unidades UTF-16).

Si no cumple: 400, `{"mensaje": ...}`, texto en el idioma del usuario
(`categoria.*` en los bundles de `habitos`).

## Endpoints

| Método y ruta | Resultado |
|---|---|
| `GET /usuario/{usuarioId}` | 200, lista de `CategoriaDTO`: las globales y las del usuario sin archivar. 403 con el id de otro. |
| `POST /` | 201 con la `CategoriaDTO` creada. El creador sale del token; `codigo` (null) y `esGlobal` (false) los pone el servidor. |
| `PUT /{id}` | 200 con la `CategoriaDTO`. Cambia solo `nombre` e `icono`; un `icono` null lo quita. |
| `DELETE /{id}` | 200. Ver «Borrar». |

`PUT` y `DELETE`: 404 si no existe o está archivada; 403 si no es del usuario
del token. Las globales (creador null) no se editan ni se borran: 403.

## Conflictos (409, `ConflictoException`)

- El nombre, recortado y sin distinguir mayúsculas, coincide con otra
  categoría propia sin archivar del usuario o con una global (su `nombre` en
  la base de datos, no su traducción). Al editar no cuenta la propia
  categoría. Un nombre archivado se puede volver a usar.
- El usuario ya tiene **20** categorías propias sin archivar (solo al crear).

Dos nombres iguales de usuarios distintos sí valen.

## Borrar (es archivar, desde la V50)

En una sola transacción, con el usuario bloqueado primero: se avisa a las apps
(`OyenteCategorias.alArchivar`) y la categoría queda **archivada**
(`categoria.archivada`): sale del `GET`, no se elige para un hábito ni para
una sesión, no cuenta en el tope y su nombre se puede volver a crear. La fila
se queda.

- **Norday Habits** deja sin categoría (`tipo = null`) todos los hábitos que la
  usan, activos o no, pausados o no; ningún hábito se borra ni cambia nada más
  (`IHabitoDAO.quitarCategoria`, un `UPDATE` en lote). Decisión de entonces:
  `docs/decisiones/2026-11-22-borrar-categoria-deja-habitos-sin-categoria.md`.
- **Norday Focus** conserva la categoría en sus sesiones, para el historial y
  las estadísticas.

**La baja** sí la borra: `LimpiadorCategorias` borra las propias del usuario,
también las archivadas, tras avisar (`alBorrar`) para que hábitos y sesiones
la suelten. **Juntar un invitado:** `FusionadorCategorias` (ver
`cuenta-invitado.md`, «Juntar»).

## Bloqueos y logros

Crear, editar y borrar bloquean primero al usuario (`IUsuarioDAO.bloquear`):
el tope de 20 y la unicidad de nombre se comprueban contando, y dos peticiones
a la vez se colarían sin ese bloqueo. Crear la primera categoría concede
`PRIMERA_CATEGORIA`, venga de la app que venga (`OyenteCategoriasHabitos.alCrear`
→ `LogrosHabitosService.evaluarTrasCrearCategoria`).

## Tests

`CategoriasApiTest` (`norday-server`, `@SpringBootTest` contra `habitos_db_test`)
cubre todo lo anterior, incluido el archivado con dos hábitos;
`CategoriaServiceTest` (motor) el orden y los avisos; `JuntarInvitadoTest`,
juntar y la baja; `CategoriasEnfoqueTest`, lo de Focus. Tiene que ser de
integración: el fallo original es de la clave ajena y un unitario con DAOs
mockeados no lo ve. `AutorizacionPorUsuarioTest` ya cubre el 403 del `GET`
con el id de otro usuario.

## Casillas del cuarto de Nori (producto, no categoría del usuario)

T-068a, sitios cambiados en T-109a (V43) y sustituidos por casillas en T-111d
(V46). `alfombra`, `planta` y `lampara_leer` son la categoría de un producto de
la tienda (`producto.categoria`), no una categoría propia de `/api/categorias`.
Son las casillas del cuarto donde se coloca un objeto (`OBJETO_*` en
`CatalogoGamificacionInitializer`), escritas en minúscula como en
`assets/cuarto/casillas_nori_v1.json` del core. Como con `Cabeza` o `Cuerpo`,
**una sola cosa puesta por casilla** en `usuario_equipado`: poner un objeto en
una casilla sustituye al que hubiera; las prendas no la tocan. Habrá más
casillas (`cama`, `mesilla`, `despertador`, `libreria`, `sillon`,
`lampara_techo`, `cortina`, `pared`, `suelo`, `techo`) cuando haya productos
para ellas.

Los sitios viejos (`Suelo`, `Izquierda`, `Derecha`, `Rincon`, `Arriba`) y los
fondos (`Fondo`) ya no existen. La V46 pasó `Suelo` a `alfombra`, `Izquierda` a
`planta` (monstera y girasol) o `lampara_leer` (lámpara) y `Rincon` a `planta`
(bonsái). Monstera, girasol y bonsái comparten `planta`: a quien tuviera una
planta en `Izquierda` y el bonsái en `Rincon` se le queda la de `Izquierda`. Lo
puesto en `Arriba` y `Fondo`, el cojín, los libros y el farolillo (retirados, ver
`catalogos.md`) deja de estar puesto. En todos los casos el objeto sigue siendo
suyo.
