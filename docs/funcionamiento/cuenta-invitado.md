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

- `login` con su correo de relleno: «Email no encontrado».
- `RecuperacionService.solicitarCodigo` lo trata como si no existiera.

## Lo que falta

- Convertir la cuenta en una de verdad al registrarse (cambiar correo,
  contraseña, proveedor y borrar `secreto_invitado`): **T-107b**.
- Borrar las cuentas de invitado abandonadas: **T-107c**.
