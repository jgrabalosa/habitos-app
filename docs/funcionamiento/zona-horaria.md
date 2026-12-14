# Zona horaria y locale

Movido desde `CLAUDE.md` (T-005a).

Ningún cálculo de "hoy" de cara al usuario puede usar `LocalDate.now()` sin
zona. La zona sale siempre del usuario, vía `ZonaUsuarioService`. Los sellos
de auditoría (`fechaRegistro`, `UsuarioLogro`, `UsuarioMoneda`,
`UsuarioProducto`) van en UTC explícito: no son días de usuario. Las
caducidades absolutas (código de recuperación) son instantes, no días, y no
se tocan.

La JVM **no** fija zona por defecto — se eliminó el `TimeZone.setDefault`.
Toma la del sistema operativo: en el VPS es `Europe/Madrid`. Nada del
código debe depender de ese valor. Lo que necesite UTC lo pide explícito,
como hacen los sellos de auditoría del párrafo anterior.

El «hoy» de un hábito (completar, deshacer, poner al día el objetivo, los
destinos de minutos de Focus) sale de `DiaUsuario.hoyDe`, en la zona de su
dueño: es la única lectura del reloj de esos caminos, y los tests la fijan
ahí. Antes vivía en `RachaService`, retirado con la racha (T-150).
