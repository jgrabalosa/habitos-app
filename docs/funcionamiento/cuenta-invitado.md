# Cuenta de invitado

Quien instala la app puede probarla sin registrarse. El servidor le crea una
**cuenta de invitado**: un usuario más, con su `usuario_id`, así que todo lo
demás (hábitos, monedas, logros, mascota) funciona igual. No tiene correo de
verdad ni contraseña. Se marca con `proveedor_auth = 'INVITADO'`
(`Usuario.PROVEEDOR_INVITADO`); no hay columna booleana.

La app genera un **secreto aleatorio**, lo guarda cifrado en el móvil y lo usa
para crear la cuenta y para volver a entrar cuando el token (30 días) caduca.

## Valores de relleno

`email`, `nombre`, `username` y `contrasena` siguen siendo obligatorios y con
sus validaciones (`@NotBlank`, `@Email`, `@Size`), que no se tocan. El invitado
lleva valores que las cumplen:

| Campo | Valor | Por qué |
|---|---|---|
| `email` | `invitado-<32 hex>@norday.invalid` | `.invalid` es un dominio reservado: ningún correo llega nunca. El UUID lo hace único. |
| `nombre` | `Invitado` | |
| `username` | `invitado_` + 8 hex aleatorios | Si choca con uno existente se genera otro (máximo 5 intentos). |
| `contrasena` | hash de un UUID aleatorio | Como las cuentas de Google: nadie la conoce. |

## Endpoints

Los dos están en `permitAll` (son de API, no de la web estática) y en el
`RateLimitFilter` (10 por minuto y por IP).

- `POST /api/usuarios/invitado`, cuerpo `{"secreto": "..."}`. Crea la cuenta,
  no manda correo de bienvenida, llama a `asegurarIdentidadSiProcede` desde el
  controlador y responde **201** con el mismo cuerpo que `login-google`
  (`esNuevo: true`). Secreto no válido: 400, sin crear nada.
- `POST /api/usuarios/invitado/entrar`, cuerpo `{"usuarioId": 123, "secreto": "..."}`.
  Si el usuario existe, es `INVITADO`, tiene secreto y casa con el hash: **200**
  con la sesión (sin `esNuevo`) y un JWT nuevo. En cualquier otro caso **401**
  con el mismo cuerpo siempre, para no dar pistas.

## El secreto

- Entre **40 y 72 caracteres** de `[A-Za-z0-9_-]`. BCrypt solo usa 72 bytes. La
  app manda 32 bytes aleatorios en base64url (43 caracteres).
- Se guarda con hash BCrypt (el mismo `PasswordEncoder`) en
  `usuario.secreto_invitado` (V44, `VARCHAR(100)`, nullable). `@JsonIgnore`:
  nunca sale en una respuesta ni en la exportación.

## Lo que un invitado no puede hacer

- `login` con su correo de relleno: el mismo 401 que cualquier contraseña mala.
- Cambiarse el correo por `PUT /{id}`: 400. Para eso está convertir.
- `RecuperacionService.solicitarCodigo` lo trata como si no existiera.

## Convertir

Cuando el invitado decide «guardar» su progreso, **su misma fila** de `usuario`
pasa a ser una cuenta normal. No se mueve ningún dato: hábitos, monedas, Nori y
lo demás siguen colgando del mismo `usuario_id`. Ambos endpoints piden la sesión
del propio usuario (otro id: 403).

- `POST /api/usuarios/{id}/convertir`, cuerpo `{"nombre"?, "email", "contrasena"}`.
  Se valida como el registro (correo válido de hasta 150 caracteres, contraseña
  de 6 o más, nombre de 2 a 100 si viene): si no, **400**. Pone el correo,
  la contraseña con hash, `proveedor_auth = 'LOCAL'` y `secreto_invitado = null`.
- `POST /api/usuarios/{id}/convertir-google`, cuerpo `{"idToken": "..."}`. Mismo
  resultado con el correo y el nombre de Google, `proveedor_auth = 'GOOGLE'` y
  una contraseña aleatoria; concede `LOGIN_GOOGLE` en la misma transacción. Token
  no válido: **400** (no 401: la app trata un 401 con sesión como «sesión
  caducada»).

En los dos, con el usuario bloqueado y releído primero (`bloquearYReleer`):

- No es `INVITADO`: **409**, «Esta cuenta ya está registrada».
- El correo ya es de otro usuario: **409**, «Ya existe un usuario con ese email».
  Convertir no junta las dos cuentas: para eso está **juntar** (abajo).
- El nombre, si no llega, es la parte del correo anterior a la arroba (máx. 100,
  mínimo 2; si no da, «Norday»). El `username` nuevo es la parte local + `_` + 4
  cifras (hasta 5 intentos).
- **`fecha_registro` no cambia.**
- Sale el correo de bienvenida (sin tumbar nunca la conversión).
- Responde **200** con la sesión y un **JWT nuevo** (el anterior llevaba el
  correo de relleno). `invitado/entrar` con el secreto de antes da 401.

## Juntar (T-213, 11-dic-2026)

Cada app crea su propio invitado. Quien usa Habits y Focus sin cuenta y guarda
las dos con el mismo correo recibe en la segunda el 409 de convertir. Con
**juntar**, entra en la cuenta que ya existe y lo hecho como invitado pasa a
ella (Quim, 11-dic: «juntar al guardar»).

- `POST /api/usuarios/{id}/juntar`, cuerpo `{"email", "contrasena"}`, y
  `POST /api/usuarios/{id}/juntar-google`, cuerpo `{"idToken"}`. Con la sesión
  del invitado `{id}` (otro id: 403). Los dos, en el `RateLimitFilter`, como el
  login.
- `{id}` no es `INVITADO`: **409**. Correo o contraseña que no valen, una
  cuenta de Google por la vía de la contraseña, otro invitado o él mismo:
  **400** (no 401, como en convertir-google). Con Google, el correo lo verifica
  Google y la cuenta puede ser de correo o de Google (la de correo pasa a
  Google, como en `login-google`: `seguridad-cuenta.md`); sin cuenta con ese
  correo, 400 (para eso está convertir-google).
- Las dos filas, bloqueadas en orden de id (`bloquearYReleer`); cada módulo
  pasa lo suyo con su `FusionadorDatosUsuario` (el mismo patrón que los
  limpiadores: `datos-de-usuario.md`) y después el invitado se borra con
  `eliminarCuenta`, que se lleva lo que no ha pasado. Todo en una transacción.
- **Responde 200** con la sesión de la cuenta y un JWT nuevo; el secreto del
  invitado ya no entra (el invitado no existe).

**Qué pasa con cada cosa:**

| Del invitado | A la cuenta |
|---|---|
| Hábitos, con sus registros, ritmos, objetivos, hitos y reversiones; avisos de la app | Pasan tal cual |
| Monedas | Se suman (los movimientos pasan a la cuenta) |
| Logros | Los que la cuenta no tiene, con su fecha; en los de los dos, la fecha más antigua |
| Lo comprado | Lo CONSUMIBLE suma cantidades; lo único que la cuenta no tiene pasa sin poner; lo que ya tiene no se duplica |
| Los regalos (D-125, F12; un movimiento `REGALO`: la identidad, la comida y la alfombra de bienvenida, lo que cuesta 0, lo que se otorga) | **La identidad regalada no pasa nunca**, ni su logro (`IDENTIDAD_…`) ni las monedas de ese logro: la cuenta se queda con la suya, puesta. **Cualquier otro regalo que la cuenta ya recibió** (un `REGALO` suyo del mismo producto) **no pasa**: lo único no pasa y, de lo que se gasta, se descuentan las unidades regaladas (nunca por debajo de cero). Los que la cuenta no recibió pasan como lo demás. Lo comprado pasa siempre, con sus monedas (`FusionadorGamificacion.quitarRegalosQueNoPasan`) |
| Comidas probadas | Las nuevas pasan; en las de los dos, las veces se suman y la primera vez es la más antigua |
| Nori | Se queda el de la cuenta (nombre, fase, lo puesto, el cuarto) con la experiencia del invitado sumada; sin Nori en la cuenta, pasa el del invitado |
| Sesiones de Focus | Pasan, salvo las que se solapan con una de la cuenta |
| Categorías propias (V50, `FusionadorCategorias`) | Pasan todas, también las archivadas. Con el mismo nombre que una sin archivar de la cuenta (recortado, sin distinguir mayúsculas), lo que la llevaba (hábitos y sesiones) pasa a la de la cuenta (`OyenteCategorias.alReasignar`) y la del invitado queda archivada. El tope de 20 no se aplica al juntar |
| Conocimiento | Lecturas y respuestas pasan; en lo que es uno por píldora, categoría, reto o cuenta (el aviso, V52), si los dos tienen, se queda el de la cuenta, salvo lo que el invitado tenía por leer y la cuenta había apartado o solo visto, que sigue por leer. De cada subtema (V54), lo encendido o apagado es lo de la cuenta y el nivel y las medallas, los mejores de los dos (`conocimiento.md`) |
| Tokens de avisos | Pasan en las apps en que la cuenta no tiene |
| Apps usadas | Unión (primer uso más antiguo, último más reciente) |
| Preferencias, identidad, zona | Se quedan las de la cuenta |

`JuntarInvitadoTest` lo prueba de punta a punta y comprueba que cada
`Limpiador*` tiene su `Fusionador*` (menos el de los códigos de recuperación,
que cuelgan del correo de relleno).

## Limpieza

`LimpiezaInvitadosScheduler` (motor, `core.service`) corre una vez al día a las
04:40 UTC y borra las cuentas `INVITADO` que nadie ha abierto en **90 días**
(`DIAS_SIN_ABRIR`; **provisional**, lo decide Quim). Cuenta como último uso
`ultimo_acceso` o, si es nulo, `fecha_registro`. Borra como mucho 500 por vuelta
(`MAXIMO_POR_VUELTA`), las más viejas primero, cada una con
`UsuarioService.eliminarCuenta` en su propia transacción: el mismo borrado que
la baja de cuenta. Antes de borrar vuelve a comprobar que la cuenta sigue siendo
`INVITADO` (si se convirtió, no se toca). Un fallo con una cuenta se apunta
(`log.warn` con el id) y sigue con las demás. `LOCAL` y `GOOGLE` no se tocan nunca.
