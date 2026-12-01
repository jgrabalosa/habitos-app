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
  `usuario.secreto_invitado` (V43, `VARCHAR(100)`, nullable). `@JsonIgnore`:
  nunca sale en una respuesta ni en la exportación.

## Lo que un invitado no puede hacer

- `login` con su correo de relleno: «Email no encontrado».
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
  **No se juntan las dos cuentas**; la app avisa de que entrar en la otra pierde
  lo del invitado y decide qué hacer.
- El nombre, si no llega, es la parte del correo anterior a la arroba (máx. 100,
  mínimo 2; si no da, «Norday»). El `username` nuevo es la parte local + `_` + 4
  cifras (hasta 5 intentos).
- **`fecha_registro` no cambia.**
- Sale el correo de bienvenida (sin tumbar nunca la conversión).
- Responde **200** con la sesión y un **JWT nuevo** (el anterior llevaba el
  correo de relleno). `invitado/entrar` con el secreto de antes da 401.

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
