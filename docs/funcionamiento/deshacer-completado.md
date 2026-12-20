# Deshacer un completado: ReversionRegistro

Movido desde `CLAUDE.md` (T-005a).

Deshacer un completado revierte todos sus efectos. Al completar,
`RegistroService` guarda una `ReversionRegistro` ligada al registro: las
monedas y la XP que dio ese completado, el estado previo del día completo de
la mascota, y, en `ReversionLogro`, cada logro que desbloqueó, incluidos los
que dispara la mascota.

Al deshacer:

- los logros se retiran, para que puedan volver a concederse;
- las monedas no se borran, se compensan con un movimiento de signo
  contrario: el libro de `UsuarioMoneda` es de sólo añadir, y se permite
  saldo negativo;
- la XP se resta en lo que dio el completado, sin volver al valor previo,
  que borraría la ganada después.

**La racha ya no se guarda ni se restaura (T-039).** Desde el 21-oct-2026
(C3) completar no actualiza la `Racha`, así que restaurarla al deshacer
dejaba lo mismo que había. Desde entonces la `ReversionRegistro` se creaba
con las cuatro columnas de la racha a `null` y deshacer no las leía.

La racha se retiró entera en T-150, y con ella esas cuatro columnas:
la V48 borra la tabla `racha` y, de `reversion_registro`,
`racha_actual_previa`, `racha_maxima_previa`, `periodo_meta_alcanzada_previo`
y `ultima_fecha_previa`. La entidad ya no tiene esos campos: con
`ddl-auto=validate`, un campo cuya columna no existe impide arrancar. Los
valores que conservaban las filas antiguas no los usaba nadie.

**Todo efecto nuevo que se añada a un completado tiene que quedar en la
reversión.** Si no, deshacer lo deja puesto y el usuario se queda con
puntos, XP o logros que no le tocan.

## Lo ganado en el detalle del hábito (D-126, 20-dic-2026)

`GET /api/habitos/{id}/detalle` lee también las reversiones: cada elemento de
`ultimosRegistros` (`RegistroResumenDTO`) lleva `monedas`, `xp` y `logros`
(códigos), sacados de su `ReversionRegistro` (`HabitoService.anotarGanado`, una
consulta para los 10 con `IReversionRegistroDAO.findByRegistros`). Las monedas
son **todas las del paso**, también las de sus logros (lo que devolvería
deshacer); el historial de Focus, en cambio, enseña del hábito `puntosGanados`,
sin las de los logros. Sin reversión (anteriores a la V9), `monedas` y `xp` van
a `null` («no se sabe», no 0) y `logros` vacía; la `xp` también es `null` antes
de la V13. Un logro que ya no existe se salta. Solo salida: la APK publicada no
lee estos campos. Tests: `GanadoDetalleTest`.
