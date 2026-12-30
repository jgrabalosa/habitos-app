# Backups y restauración

> Este repositorio es **público**. Aquí no van ni la IP, ni el nombre de la
> máquina, ni credenciales.

Hay dos piezas: el VPS genera las copias, y una máquina Windows se las trae.
Ninguna de las dos demuestra nada por sí sola.

## En el VPS

`/root/backup_bd.sh`, cron `0 3 * * *`. Vuelca **las dos bases**, producción
y staging, a `/root/backups/`, con retención real de **ocho o nueve días**. El
log es `/root/backups/backup.log`, pero lo escribe la redirección del cron
(`>> backup.log 2>&1`), no el script: en una ejecución manual los mensajes
salen por pantalla y no quedan en el log.

**No son siete.** `find -mtime +7` borra lo que supera estrictamente ocho
períodos de 24 h contados desde el instante en que corre el `find`, y ese
instante depende de cuánto tarden los dos `pg_dump` de esa madrugada. El
script está bien: lo que estaba mal era la cifra escrita aquí.

Cada dump se escribe a `.tmp` y sólo se renombra si `pg_dump` termina bien.
Sin eso, un fichero a medias con nombre de dump válido se copia y se da por
bueno.

El volcado lo hace el superusuario, así que el cambio de dueño de los objetos
de staging no le afecta.

**El `find` de retención sólo borra `habitos_db_*.dump`.** Un volcado manual
con otro nombre (`.sql`, `pre_*`) no se limpia nunca. O va a `/root/backups/`
con nombre de dump, o se borra al terminar.

La copia a Google Drive con `rclone` se retiró el 24-sep-2026: se quitó del
script, se borró el remoto, se desinstaló `rclone` del VPS y se revocó el
acceso en la cuenta de Google. **Desde entonces, la única copia fuera del VPS
es la de Windows**, con la limitación que se explica abajo: no es diaria.

## En Windows

Tarea programada `\Norday\Descargar backups BD`. El script y su log están en
`C:\Dev\Norday\backups-bd\`.

Por cada copia: la descarga, verifica el hash y comprueba que `pg_restore`
puede leerla. Si no puede, borra la copia y lo registra como error.

Detalles que costaron encontrarse:

- **La tarea corre "al iniciar sesión" con retraso, no "al iniciar el
  equipo".** Al arrancar correría como SYSTEM y no vería la clave SSH del
  usuario.
- `ssh` lanzado desde una tarea programada puede quedarse colgado con la
  sesión remota ya terminada. Va con `-n`, la entrada redirigida a un fichero
  vacío y un límite de tiempo que lo mate con sus hijos (`taskkill /T /F`:
  `scp` lanza su propio `ssh`).
- **`267009` en `LastTaskResult` es "la tarea sigue en ejecución"**
  (`0x41301`), no un error.
- PowerShell 5.1 lee los `.ps1` sin BOM como ANSI: el script va sin acentos,
  o guardado con BOM.
- El patrón de fecha tolera `_` y `-` entre fecha y hora, así que los dumps
  manuales conviven con los del cron sin romper la retención.

**Consecuencia: la copia externa no es diaria.** Si el equipo no se enciende,
ese día no hay copia. El 13-sep-2026 no hubo ninguna ejecución. Mientras la
tarea dependa del inicio de sesión, los dumps del VPS son la única copia
garantizada, y la de Windows es un refuerzo, no un segundo respaldo fiable.

## Qué demuestra cada comprobación

Son tres niveles y no son intercambiables:

1. **Que existe** — el fichero está y tiene fecha de hoy. Un mensaje de éxito
   impreso por el propio script no cuenta: `backup_bd.sh`, cuando aún subía a
   Drive, llegó a escribir "(local + Drive)" aunque `pg_dump` o `rclone`
   fallaran. Se verifica contra el destino, no contra el log.
2. **Que es idéntico** — el hash coincide. Pero un dump truncado copiado bien
   tiene el mismo hash que el original truncado.
3. **Que se puede leer** — `pg_restore -l` lo lista sin error, o
   `pg_restore -f NUL` (`-f /dev/null` en Linux).

Y ninguno de los tres demuestra que se pueda **restaurar**. Eso sólo lo
demuestra una restauración real.

**Sin errores no es lo mismo que funcionando.** Si el origen deja de generar
copias, el que las descarga no ve nada nuevo y termina con "0 errores". Por
eso el script comprueba además la antigüedad de la última copia.

## Prueba de restauración

Una vez al mes, y después de cada migración de Flyway que cambie el esquema.

**Última: 30-dic-2026**, en el VPS, sobre una base desechable
(`habitos_restore_prueba`, creada y borrada en el mismo PostgreSQL 18 de
producción, que solo se leyó), con `habitos_db_2026-12-30_0300.dump`, el
primero del cron con la V55: `pg_restore --no-owner --no-acl --exit-on-error`
sin error, 46 tablas, las mismas que producción, Flyway en la 55 con
`success = t`, 37 usuarios y 1.134 registros. Comparado a las 19:37 por ID de
usuario y por filas de cada tabla: solo lo que había cambiado desde las 03:00
(cinco altas, una baja y la actividad del día).

**La siguiente:** en un mes, o antes si una migración cambia el esquema. Anotar aquí cada una
con su fecha y sus cifras: sin eso no se sabe si toca.

**Contar las tablas de un dump:** `pg_restore -l <dump> | grep -cE '^[0-9]+; [0-9]+ [0-9]+ TABLE [a-z_]+ '`.
Con un simple `grep ' TABLE '` entran también los datos, los permisos (`ACL`) y los
comentarios: el 30-dic salían 53 en vez de 46.

Anterior: 20-dic-2026, igual, con dos dumps: el de las 20:35 (Flyway 49, 30
usuarios) y el de las 22:58 (Flyway 51, 31 usuarios, 1.009 registros), 42
tablas en los dos y todo como producción. Antes, 24-nov-2026, con `habitos_db_2026-11-24_0300.dump` en Windows (30
tablas, Flyway 33, 28 usuarios idénticos por ID, 95 hábitos, 828 registros).
Más antiguas: 24-sep-2026, `habitos_db_2026-09-24_0300.dump`, 21 tablas,
Flyway 13, 6 usuarios, 10 hábitos y 11 registros (el único usuario que
faltaba en producción se borró después del dump); 11-sep-2026, `habitos_db_2026-09-11_0300.dump`, 21 tablas, 6
usuarios, 10 hábitos y 38 registros.

Contra el PostgreSQL 18 local, **puerto 5434**, sobre una base desechable —
nunca contra `habitos_db` local. `pg_restore --no-owner --no-acl
--exit-on-error`, comparar el número de tablas con lo que lista
`pg_restore -l`, comprobar que la última fila de `flyway_schema_history` es
la versión esperada con `success = t`, y borrar la base al terminar.
La contraseña del `postgres` local se pide en su propio pegado, con
`Read-Host -AsSecureString` y pasada a `PGPASSWORD`, nunca con `Read-Host`
a secas: enseña lo que se escribe (24-nov-2026: salió en el chat y hubo que
cambiarla). Al terminar, `Remove-Item Env:PGPASSWORD`.

**O en el VPS** (como el 20-dic), como `root`: `sudo -u postgres createdb
habitos_restore_prueba`, `sudo -u postgres pg_restore --no-owner --no-acl
--exit-on-error -d habitos_restore_prueba < <dump>` (el dump entra por la
redirección de `root`: `postgres` no puede leer `/root/backups/`), las
comprobaciones contra `habitos_db` y `dropdb habitos_restore_prueba` al
acabar. Sin contraseñas ni descargas, pero no prueba la copia de Windows.

**Los datos se comparan por ID, no por recuento.** Contar en producción los
usuarios dados de alta antes de la hora del dump no cuadra si alguno se ha
borrado después. Se listan `usuario_id` y `fecha_registro` en las dos bases y
se comparan fila a fila.

**Un `pg_restore` más antiguo que el servidor que hizo el dump falla** con
"unsupported version in file header" aunque el dump esté bien. Hay que usar
el cliente de la misma versión mayor o superior. La versión menor no importa:
un `pg_restore` 18.4 restaura sin problema un dump de un servidor 18.6.

## Si algún día se restaura producción de verdad

Dos cosas antes de arrancar el servicio, porque una sesión es solo el id del usuario:

1. **Adelantar los ids:** las cuentas creadas después del dump ya no están, pero sus
   móviles guardan una sesión de hasta 30 días. Si otra persona recibe ese mismo id, esa
   sesión entra en su cuenta. `SELECT setval(pg_get_serial_sequence('usuario','usuario_id'),
   (SELECT max(usuario_id) FROM usuario) + 100000);`, como `postgres`, en la base restaurada.
2. **Volver a borrar las cuentas que se dieron de baja después del dump:** vuelven con él.

## Comparar producción con staging

`pg_restore -l` de los dos dumps y comparar las entradas. El dump de staging
trae una entrada `SCHEMA - public` que el de producción no tiene: en staging
se reasignó explícitamente el dueño del esquema `public` y `pg_dump` lo
registra, mientras que producción conserva el dueño por defecto. Es
inofensivo y explica una diferencia de una línea en el recuento.
