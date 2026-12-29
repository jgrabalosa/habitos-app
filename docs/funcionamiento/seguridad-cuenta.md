# Seguridad de la cuenta: sesiones, contraseña, correo y errores

Del 24-dic-2026. Tests: `SeguridadDeLaCuentaTest` y `UsuarioServiceTest`.

## Las sesiones (`SesionService`, V55)

- El token (JWT, 30 días) no se guarda en ningún sitio. Lleva el id del usuario y
  la **tanda** de la cuenta (`usuario.version_sesion`) cuando se creó. `JwtFilter`
  solo lo acepta si la cuenta sigue en esa tanda: una consulta por clave primaria
  en cada petición con sesión.
- **Con la cuenta borrada, tampoco vale: 401** (Quim, 28-dic-2026; también la del invitado
  ya juntado). Hasta entonces pasaba el filtro y cada sitio contestaba 404: no salía ningún
  dato, pero las otras apps no se enteraban y seguían abiertas con lo guardado en el móvil.
  `BarridoDeSesionesTest` lo comprueba en **todas** las direcciones, que saca de Spring.
- **`SesionService.cerrarTodas` sube la tanda** y deja fuera a todos los tokens de la
  cuenta, en todos los móviles y en todas las apps. Pasa al **cambiar la contraseña**, al
  **restablecerla** y cuando **una cuenta de correo pasa a Google** (`login-google` o
  `juntar-google`, solo la primera vez).
- **Con las sesiones se van los avisos** (`DispositivoService.olvidarAlCerrarSesiones`): el
  móvil que se queda fuera no sigue recibiéndolos. Al cambiar la contraseña conserva los suyos
  la app desde la que se cambia (`X-Norday-App`). Al volver a entrar, la app manda su token.
- **Un token de antes de la V55** no lleva tanda y cuenta como 0: desplegar no echa a nadie.
- **Los tokens los da `SesionService.tokenPara(usuario)`**, nunca `jwtUtil.generateToken(id,
  email)`, que es de la tanda 0 (la usan los tests).
- `version_sesion` es `updatable = false`: guardar al usuario entero desde una copia
  vieja no reabre lo que otro acaba de cerrar.
- **`PUT /{id}/contrasena` responde con una sesión nueva** (el mismo cuerpo que el login).
  Una app que no la lea recibe un 401 en su siguiente petición y manda al login.

## Cambiar el correo (`PUT /{id}`)

- Cuerpo: el de siempre más `contrasena`, **la actual**. Si llega, tiene que ser la
  buena (400). Si no llega, manda la propiedad `norday.cuenta.correo-pide-contrasena`:
  apagada por defecto, porque las apps publicadas no la mandan. **Se enciende** en el
  `application.properties` de cada máquina cuando la versión mínima de todas las apps
  (`version_app`) ya la mande.
- Siempre sale un aviso a la dirección de antes (`email.correo.cambiado.*`, del bundle `core`).
- Correo o nombre de usuario ya en uso: 409. Una cuenta de Google o un invitado: 400.

## Recuperar la contraseña

- **Cinco intentos por código** (`codigo_recuperacion.intentos`, V55). Se apuntan antes de
  comparar y en un solo `UPDATE`: muchos a la vez no se cuelan.
- **Un correo por minuto y diez al día** a la misma cuenta. Pedirlo otra vez antes no
  hace nada, y el código que ya salió sigue valiendo.
- `/recuperar` contesta sin esperar (`SegundoPlano`): ni la respuesta ni lo que tarda
  dicen si hay cuenta.

## El login

Siempre el mismo 401 y el mismo texto, y siempre se comprueba una contraseña, aunque no
haya cuenta: cuesta lo mismo. La app no enseña ese texto; mira el código HTTP.

## `SegundoPlano`

Un hilo y una cola de 200, para lo que no debe esperar quien hace la petición. Dentro de
una transacción, la tarea sale cuando confirma; si se deshace, no sale.

## Los errores

- **Lo que tiene que explicar algo lleva su excepción** (`PeticionInvalidaException`, 400;
  `ConflictoException`, 409; `IllegalArgumentException`, 400) y su mensaje llega al cliente.
- **Cualquier otra `RuntimeException` da 400 con un texto fijo**; el detalle, solo en el log.
  Un `new RuntimeException("…")` ya no explica nada a nadie.

## Los topes

- `RateLimitFilter`: 10 por minuto y por IP. Además del login y compañía, los `PUT` de
  `/{id}` y `/{id}/contrasena`.
- 100 hábitos por usuario (`HabitoService.MAX_HABITOS`, 409).
- El alta no acepta `proveedorAuth`: siempre `LOCAL`.
