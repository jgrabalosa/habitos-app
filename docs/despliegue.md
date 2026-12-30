# Despliegue

> Este repositorio es **público**. Aquí no van ni la IP, ni el nombre de la
> máquina, ni la ruta de la clave SSH, ni ninguna credencial. Los datos de
> acceso viven fuera del repo.

## Dos despliegues en la misma máquina

| | Producción | Staging |
|---|---|---|
| Ruta | `/opt/norday-backend` | `/opt/norday-backend-staging` |
| Servicio | `norday-backend` | `norday-backend-staging` |
| Base de datos | `habitos_db` | `habitos_db_staging` |
| Usuario de Postgres | `habitos_app` | `norday_staging` |
| Perfil Spring | ninguno activo | `staging` |
| Configuración | empaquetada en el jar | `config/application.properties`, fuera del jar |

Los dos son clones de este repositorio que se compilan en el propio servidor.
El `application.properties` de producción está en `.gitignore` —es el único
fichero de configuración que el `.gitignore` excluye— y sólo existe en la
máquina: hay que editarlo allí y el `git pull` nunca lo trae. El
`application-staging.properties`, en cambio, **sí** está versionado: viaja en
el repositorio y llega a la máquina con el `git pull`, así que se edita aquí y
no allí.

Existe además una tercera base de datos, `habitos_db_test`, contra la que corren
los `@SpringBootTest`. La apunta
`norday-server/src/test/resources/application.properties`, que **sí** está
versionado. De él depende que compilar no escriba en producción.

## Las credenciales de staging viven fuera del jar

Desde el 12-sep-2026 staging tiene su propio usuario de Postgres,
`norday_staging`, dueño de `habitos_db_staging`, de su esquema `public` y de
sus tablas y secuencias. Antes compartía el usuario de producción: las bases
estaban separadas, las llaves no.

Sus credenciales están en `/opt/norday-backend-staging/config/application.properties`,
que Spring lee por ser `./config/` respecto al `WorkingDirectory` del
servicio. Ese fichero:

- no está en el repositorio, y está excluido en `.git/info/exclude` del clon
  de la máquina para que un `git add -A` no lo capture;
- tiene permisos `600` y sobrevive a los `git pull` y a las recompilaciones;
- repite la URL de la base a propósito, para que staging no pueda acabar
  apuntando a producción si la precedencia entre ficheros cambiara.

**`application-staging.properties` está versionado y este repositorio es
público: ahí no va ninguna credencial, nunca.**

Si algún día se clona staging en otra máquina, ese fichero hay que recrearlo
a mano. Sin él, el servicio arranca leyendo el `application.properties`
empaquetado, que es el de producción.

## El procedimiento

Staging primero, siempre. Tres reglas sin excepción:

- **El código se trae antes que `mvn`**: el commit que aísla los tests puede
  ser justo el que todavía no está en la máquina.
- **El servicio se para antes de empaquetar.** `mvn clean package` con el
  servicio vivo deja el apagado a medias (`clean` borra el jar que está
  corriendo), y los tests necesitan conexiones libres en Postgres (ver
  abajo).
- **Se anota el commit** que se va a compilar, con `git --no-pager log -1`.

Staging compila una rama concreta sin rama local, con el HEAD suelto en el
commit del remoto. Lo normal es `main`; para probar otra rama, la misma receta con
su nombre, y después de vuelta a `main`. Cuál tiene hoy, en «Dónde está cada uno»:

```bash
cd /opt/norday-backend-staging
git fetch origin
git switch --detach origin/<rama>
git --no-pager log -1 --oneline
systemctl stop norday-backend-staging
mvn clean package
systemctl start norday-backend-staging
```

Y después producción, siempre desde `main` y con backup por delante:

```bash
/root/backup_bd.sh
cd /opt/norday-backend
git pull
git --no-pager log -1 --oneline
systemctl stop norday-backend
mvn clean package
systemctl start norday-backend
```

Producción queda parada lo que tarde el `package`, suite incluida: se elige
una hora de poco uso. En el VPS se usa `mvn`, no `./mvnw`.

## `mvn clean package` va SIN `-DskipTests`

No es un descuido: es la regla. Cinco tests estuvieron rotos tres sesiones sin
que nadie se enterara porque el despliegue se los saltaba.

Los tests **no** son solo mocks: los `@SpringBootTest` de `norday-server`
(los de concurrencia y los de integración) levantan el contexto contra
Postgres de verdad, en `habitos_db_test`. Para que el `package` pase en el
VPS hacen falta dos cosas:

- **`habitos_db_test`**, con `norday_test` como dueño (cómo se crea, en
  `docs/funcionamiento/tests.md`).
- **Conexiones libres en Postgres.** Cada contexto de test guarda su pool
  (hasta 5) y la suite levanta varios; con el servicio que se despliega
  todavía vivo, sus conexiones también cuentan. Si salta «remaining connection
  slots are reserved», no se reintenta con `-DskipTests`: se mira qué tiene
  conexiones abiertas (`SELECT datname, count(*) FROM pg_stat_activity GROUP
  BY datname;`).

## El contenido de Conocimiento

Las píldoras se cargan con `importar-contenido` (qué hace, en
`docs/funcionamiento/contenido-conocimiento.md`), **después** de desplegar, con el
servicio en marcha y desde su carpeta. Sin ellas la app no tiene nada que enseñar.
La carpeta del contenido (un repositorio privado) se copia entera a
`/root/contenido`, borrando antes la que hubiera: lo que sobre de una copia vieja
se importaría también. En staging:

```bash
cd /opt/norday-backend-staging
java -jar norday-server/target/norday-server-*.jar importar-contenido /root/contenido --simular --spring.profiles.active=staging 2>&1 | tee /tmp/importar.txt | grep -E '^(Ramas|Fuentes|Rutas|Píldoras|Retos): |^(ERROR|CON ERRORES|ENSAYO|IMPORTADO|No |Uso)' | awk '!v[$0]++'
```

Salen las cinco cuentas, los errores si los hay y cómo ha acabado (el `awk` quita las
repetidas: cada línea sale también en el log). Los avisos no: son muchos y tapaban lo
demás. La salida entera queda en `/tmp/importar.txt`; los avisos,
`grep ^AVISO /tmp/importar.txt | sort -u`. Si no sale nada, no ha llegado a arrancar: se mira
ahí.

Si acaba en `ENSAYO: no se ha guardado nada.` y las cuentas son las esperadas, lo
mismo sin `--simular`: tiene que acabar en `IMPORTADO.`. En producción, con el
backup hecho, desde `/opt/norday-backend` y sin el `--spring.profiles.active`.

**La primera vez, antes de importar,** se borran las tres ramas (`FILOSOFIA`,
`HISTORIA`, `CIENCIA`) y las seis píldoras de prueba sin `codigo` que se metieron
a mano en su día: el importador no las toca. Con la V54 ya no se verían (Match y la
Biblioteca solo miran píldoras con ruta), pero sobran. En producción siguen (mirado
el 22-dic-2026: nadie las ha leído ni las tiene en sus preferencias).

## Cómo se comprueba que arrancó

Mirando la **hora** de la línea `Started NordayApplication` en el log:

```bash
journalctl -u norday-backend -n 50 --no-pager | grep "Started NordayApplication"
```

`systemctl is-active` no vale: sólo dice que el proceso existe, no que Spring
haya levantado el contexto. El arranque tarda entre 17 y 70 segundos, así que un
`sleep` corto tampoco demuestra nada.

## Línea base de contrato

Una línea base sólo se puede capturar **antes** de desplegar. Después ya no
hay con qué comparar.

El procedimiento: capturar las respuestas de los endpoints afectados, hacer
el despliegue, capturarlas otra vez y comparar con `diff -r`. Normalizar las
dos con el mismo `json.dump(..., sort_keys=True, ensure_ascii=False)`.
Lo que depende de "hoy" obliga a que el antes y el después sean el mismo
día. `/dashboard` y `/semana` se retiraron en T-039 y ya no se piden. **Antes de
parar producción se comprueba que las respuestas de «antes» están y son todas
200:** el 30-dic-2026 no había ninguna, porque la cuenta elegida ya no existía.

Hace falta un token, y se firma con el `jwt.secret` que viaja dentro del jar
del servicio, en `BOOT-INF/classes/application.properties`. Se extrae con
`python3` y `zipfile`, porque no hay `unzip`.

- **Extraer siempre a `/root`, nunca a `/tmp`**: ese fichero lleva el secreto
  y las contraseñas en claro. Se borra con `shred -u` al terminar.
- Claims: `sub` es el email del usuario, más `usuarioId`.
- **El algoritmo lo elige la biblioteca por el tamaño de la clave**, porque
  `JwtUtil` usa `Keys.hmacShaKeyFor(secreto.getBytes())` y un `signWith` sin
  algoritmo explícito. En producción el secreto son 64 bytes y sale
  **HS512**; en staging eran 46 y salía HS256. No se da por supuesto: se mide.
- Sin sesión válida (sin token, caducado o mal firmado) se devuelve **401**
  desde el 25-sep-2026; antes era 403. El 403 queda para pedir datos de otro
  usuario.

**`scripts/linea_base.py`** lo hace todo (20-nov-2026), sin dejar el secreto
en disco: lo lee del `config/` del servicio o del jar en memoria y firma con
el algoritmo que toca por el tamaño de la clave (comprobado contra jjwt).
Pide, para un usuario, el resumen, tres hábitos con su detalle y sus
registros, la mascota, el inventario y el catálogo, y los guarda en `/root/linea-base/<fase>/`. Como
`root`, desde la carpeta del servicio:

```bash
python3 -I scripts/linea_base.py antes <usuarioId>     # con el backend viejo arrancado
python3 -I scripts/linea_base.py despues <usuarioId>   # con el nuevo, el mismo día
python3 -I scripts/linea_base.py comparar              # tiene que decir «SOLO AÑADE»
```

`comparar` marca como «ROMPE» una clave que desaparece, un tipo que cambia o
un estado HTTP distinto; las claves nuevas solo se listan. Para staging:
`LB_BASE=/opt/norday-backend-staging LB_API=https://staging-api.norday.app/api
LB_BD=habitos_db_staging`. Al acabar, `rm -r /root/linea-base`.

## Dónde está cada uno

_Al día el 30-dic-2026._

| | Commit | Migración | Desde |
|---|---|---|---|
| Producción | `0cc0cb4` (`main`) | V55 | 30-dic-2026, 01:23 |
| Staging | `0cc0cb4` (`main`) | V55 | 30-dic-2026, 01:16 |

**No queda nada pendiente de producción.** Lo último (01:23) solo cambió las dos páginas
legales. Lo que trajo la salida de antes (`e416c50`, 00:19), con Norday Conocimiento y la
seguridad de la cuenta:

| Migración | Qué trae |
|---|---|
| V52 | guardar aparte del estado, el aviso diario |
| V53 | las animaciones de las tarjetas |
| V54 | `usuario_temario` y lo ganado en cada lectura; guardar una sin leer la deja por leer |
| V55 | cerrar las sesiones y contar los intentos del código (`funcionamiento/seguridad-cuenta.md`) |

- **La V54 quita** `/hoy`, `/rutas`, `/cola`, `/categorias`, `/preferencias` y las listas
  viejas de `/pildoras`: una APK de Norday Conocimiento anterior al 28-dic-2026 no
  funciona con ella. A Norday Habits y Norday Focus no les cambia nada de eso.
- **En staging hay dos píldoras de ejemplo; en producción, aún ninguna de verdad.**
  Cuando haya píldoras nuevas, se importa el contenido (arriba).
- A producción, por `main` y con el sí de Quim.
- **La V55 no necesita APK nueva** y el jar anterior funciona con ella. Lo único que nota
  quien tenga la app publicada: al cambiar la contraseña, tiene que volver a entrar.
- Con ella va Spring Boot 3.5.16, en las dos.
- La siguiente migración libre es la V56.

**Con la V50 aplicada no se vuelve a un jar anterior, ni con la V52, ni con la V54**
(uno anterior no borra `usuario_temario`, y la baja de quien tenga filas ahí fallaría):
si algo falla, se arregla hacia delante o se restaura un backup (`docs/backups.md`).

### Spring Boot 4.2.1 (sin desplegar)

En la rama `wip-spring-boot-4`. No trae migraciones ni cambia ningún endpoint: el jar
anterior funciona con la misma base, así que la vuelta atrás es volver a poner el jar.

- **Jackson 3** viene con otros valores por defecto (ordena los campos, rechaza un `null`
  en un primitivo). `spring.jackson.use-jackson2-defaults=true` deja los de siempre, y va
  en `application-default.properties` **y** en `application-staging.properties`: con el
  perfil `staging` el primero no se lee. Lo vigila `ContratoJsonTest`.
- Las consultas nativas devuelven `LocalDate`, no `java.sql.Date` (Hibernate 7).
- **Antes de staging:** mirar que el `application.properties` de cada máquina no lleva
  ninguna propiedad `spring.*` renombrada (en el arranque no avisa: simplemente no hace nada).
- **En staging:** entrar con contraseña y con Google desde las dos apps, completar un
  hábito, cerrar una sesión de Focus y recibir un aviso (Firebase) y un correo.

`version_app` en producción (30-dic-2026): `habitos`, mínima 13 y recomendada
14; `enfoque` y `conocimiento`, mínima 1.

La salida de la V50 y la V51 (20-dic-2026), la de la 2.0 (V34 a V49), la de las
prendas de Nori y los despliegues conjuntos anteriores, con sus pasos y su vuelta
atrás, están en la historia de git de este fichero.

## El arte de las prendas: `/arte/` en Caddy

Las imágenes de las prendas y su manifiesto no pasan por Spring: los sirve
Caddy desde una carpeta, en el dominio de cada backend. Así la app de prueba
ve el arte de staging y la de Play, el de producción, sin configurar nada más
(la dirección sale de `NORDAY_API_URL`, quitando `/api`).

| | Staging | Producción |
|---|---|---|
| URL | `https://staging-api.norday.app/arte/` | `https://api.norday.app/arte/` |
| Carpeta | `/var/www/norday-arte-staging` | `/var/www/norday-arte` |
| Montado | 19-nov-2026 | 21-nov-2026 (con la 1.3.0) |

El bloque va dentro del de su dominio, **antes** del `handle @web` y del
`handle` de la API (en producción, con su carpeta):

```
# El arte de las prendas de Nori (Q28): ficheros con huella, inmutables; el manifiesto, 5 minutos.
handle_path /arte/* {
	root * /var/www/norday-arte-staging
	@manifiesto path /manifiesto-*.json
	@fichero not path /manifiesto-*.json
	header @manifiesto Cache-Control "public, max-age=300"
	header @fichero Cache-Control "public, max-age=31536000, immutable"
	header X-Content-Type-Options nosniff
	file_server
}
```

- **Las imágenes, un año e inmutables:** llevan la huella de sus píxeles en el
  nombre. Si un dibujo cambia, cambia el nombre.
- **El manifiesto, 5 minutos:** es lo único que cambia sin cambiar de nombre.
- `nosniff` lo pone Caddy porque estos ficheros no pasan por Spring.
- Sin `browse`: la carpeta da 404.
- La carpeta y los ficheros, de `root`, con 755 y 644.

Antes de recargar: copia del Caddyfile, `caddy validate` y comprobar que
todos los logs de `/var/log/caddy/` siguen siendo de `caddy` (ver «Cabeceras
y CSP»). Después:

```bash
curl -sI https://staging-api.norday.app/arte/manifiesto-v1.json | grep -i -E "^HTTP|cache-control|content-type"
curl -sI https://staging-api.norday.app/arte/ | grep -i "^HTTP"
curl -sI https://staging-api.norday.app/api/habitos | grep -i "^HTTP"
```

Esperado: 200 con `max-age=300` y `application/json`; 404; 401.

**El contenido** sale de `tool/nori_canonica/publicar_arte.py`, en
`norday_flutter_core` (cómo se usa, en su `docs/funcionamiento/arte-prendas.md`):
WebP con el alfa sin pérdida y el manifiesto `manifiesto-v1.json`, con la
nieve. Se genera en el PC, se copia con `scp` a `/root/` y de ahí a la
carpeta. **Sin `--manifiesto`, el que se genera sustituye al del servidor:
tiene que llevar todas las prendas.** Primero staging, se mira en la app de
prueba, y luego producción.

### La música de Focus (T-137)

Las músicas de Norday Focus van por el mismo `/arte/`, en
`sonidos/` y con su propio manifiesto, `manifiesto-sonidos-v1.json` (el del
arte, `manifiesto-v1.json`, no se toca). **El Caddyfile no cambia:** el
manifiesto casa con `@manifiesto` (5 minutos) y los `.opus`, con la huella del
fichero en el nombre, con `@fichero` (un año, inmutables).

- **Salen de `tool/publicar_sonidos.py` de Focus** (`enfoque_app_mobile`): se
  genera en el PC, fuera de los repos, se copia con `scp` a `/root/` y de ahí,
  como `root`, a la carpeta: **primero los `.opus` y después el manifiesto**,
  para que nunca apunte a un fichero que no está. Primero staging y, con el sí
  de Quim, producción con lo mismo. **Las seis de la 1.0.1, con sus muestras: en
  staging desde el 28-dic-2026 y en producción desde el 29-dic**, copiadas de una
  carpeta a la otra dentro del servidor:

  ```bash
  cd /var/www/norday-arte-staging
  install -m 644 $(grep -oE 'sonidos/[a-z0-9_.]+\.opus' manifiesto-sonidos-v1.json) /var/www/norday-arte/sonidos/
  install -m 644 manifiesto-sonidos-v1.json /var/www/norday-arte/
  ```
- **El nombre de cada `.opus` lleva las 8 primeras cifras de su SHA-256:** se
  comprueba desde fuera con `curl -s <dirección> | sha256sum`.
- **No se enlazan desde ningún sitio** (ni la web ni nada público): la
  licencia de Pixabay deja usarlas dentro de la app, no ofrecer los archivos
  para descargar. La dirección solo la conoce la app, por el manifiesto. Sin
  `browse`, `/arte/sonidos/` da 404. **Ningún `.opus` de música entra en un
  repo.**
- Comprobar desde fuera, tras subir:

  ```bash
  curl -sI https://api.norday.app/arte/manifiesto-sonidos-v1.json | grep -i -E "^HTTP|cache-control|content-type"
  curl -sI https://api.norday.app/arte/sonidos/ | grep -i "^HTTP"
  curl -sI https://api.norday.app/arte/sonidos/focus_meditacion.d67e85fe.opus | grep -i -E "^HTTP|cache-control"
  ```

  (En staging, lo mismo con `staging-api.norday.app`.) Esperado: 200 con
  `max-age=300` y `application/json`; 404; 200 con `max-age=31536000,
  immutable`.

## Backups

Documentados aparte, en [`backups.md`](backups.md). Antes de desplegar en
staging hay que comprobar que existe el dump de esa madrugada, o hacer uno
manual: `backup_bd.sh` vuelca las dos bases.

## Antes de tocar configuración

Los cambios de configuración se prueban por línea de comandos antes de editar
ningún fichero. Por ejemplo, para validar un cambio de `ddl-auto`:

```bash
java -jar norday-server/target/*.jar --spring.jpa.hibernate.ddl-auto=validate
```

Y sólo si arranca, se edita el `application.properties` de la máquina.

## Los backends escuchan sólo en loopback

Los dos servicios llevan `server.address=127.0.0.1`, así que sólo aceptan
conexiones desde la propia máquina. Caddy les habla por loopback y no se ve
afectado.

- **Staging**: en `/opt/norday-backend-staging/config/application.properties`,
  el fichero externo. Sobrevive a `git pull` y a las recompilaciones.
- **Producción**: en
  `norday-server/src/main/resources/application.properties`, junto al
  `server.port`. **Ese fichero se empaqueta en el jar al compilar**, así que
  el cambio sólo surte efecto tras `mvn clean package`: un `systemctl restart`
  a secas arrancaría el jar anterior. Y como ese fichero sólo existe en la
  máquina, la línea se perdería sin ningún aviso si se restaurara desde otra
  copia.

Se verifica en dos sitios. Dónde escucha el proceso, desde el VPS:

    ss -ltnp | grep -E '8080|8081'

Debe mostrar `[::ffff:127.0.0.1]:8080` y `[::ffff:127.0.0.1]:8081`, no `*:8080`
ni `*:8081`. Esa notación es IPv6 mapeando una dirección IPv4 y equivale a
`127.0.0.1`.

Y qué ve internet, **desde fuera del VPS**, nunca desde dentro:

    Test-NetConnection -ComputerName api.norday.app -Port 8080
    Test-NetConnection -ComputerName api.norday.app -Port 443

El 8080 debe dar `TcpTestSucceeded : False` y el 443 `True`.

## Cuidado con `application-default.properties`

Ese fichero **sí** está versionado y Spring lo carga cuando no hay perfil
activo, que es el caso de producción. Lo cargan también los tests, y **por
encima** de su propia configuración, porque las propiedades de perfil ganan a
las que no lo son. No poner ahí nunca datasource, credenciales ni nada que
dependa del entorno: rompería el aislamiento de la base de datos de test.

## Cabeceras y CSP (Caddy)

Desde el 14-sep-2026 Caddy proxya los dos: producción en
`api.norday.app` → 8080, y staging en `staging-api.norday.app` → 8081.
Los dos bloques llevan las mismas cabeceras y el mismo límite de cuerpo.
Ver la sección de staging al final.

`/etc/caddy/Caddyfile` tiene un bloque `header *` con HSTS
(`includeSubDomains`), `Referrer-Policy` y el borrado de `Server` y `Via`,
más `request_body max_size 1MB`, el log de acceso y el `reverse_proxy`.

La `Content-Security-Policy` va en un bloque aparte con matcher
(`@estaticos`), no en el `header *`: se aplica sólo a `/`,
`/index.html`, `/privacidad.html` y `/eliminar-cuenta.html`. En las
respuestas JSON de la API no pinta nada. Está en los dos bloques de backend
(`api.norday.app` y `staging-api.norday.app`), que sirven los mismos estáticos.
`norday.app` tiene la suya, en el repo `norday-web` («La web en `norday.app`»).

**Estuvo documentada desde el 12-sep-2026 pero no aplicada.** El cambio
de aquel día no llegó a guardarse: `Caddyfile.antes-csp` y
`Caddyfile.antes-staging` eran idénticos byte a byte, y
`curl -sI https://api.norday.app/` no devolvía la cabecera. Se aplicó de
verdad el 14-sep. Lección: una cabecera se verifica con `curl` contra el
servidor, nunca leyendo el fichero de configuración ni dando por hecho
que un cambio descrito se aplicó.

El valor exacto que se sirve hoy (desde el 2-dic-2026):

    default-src 'none'; script-src 'self'
    https://static.cloudflareinsights.com; style-src 'self'
    'unsafe-inline'; font-src 'self'; img-src 'self'; connect-src
    https://cloudflareinsights.com; base-uri 'none'; form-action 'none'

(en el Caddyfile va todo en una sola línea).

`script-src 'self'` va limpio y sin hashes: no queda JavaScript en línea
en ningún estático ni ningún atributo `onclick`. El de la landing vive en
`js/landing.js` y el de las páginas legales en `js/legal.js`.

**Cloudflare Web Analytics (T-110, 2-dic-2026).** Las tres páginas de `static/`
llevan, justo antes de `</body>`, el fragmento de Cloudflare que cuenta
las visitas sin cookies: un `<script type='module'>` que carga
`https://static.cloudflareinsights.com/beacon.min.js` y manda cada visita
a `https://cloudflareinsights.com/cdn-cgi/rum` (responde 204). Por eso
`script-src` incluye `https://static.cloudflareinsights.com` y hay un
`connect-src https://cloudflareinsights.com`. El token del atributo
`data-cf-beacon` no es secreto. `norday.app` no pasa por el proxy de
Cloudflare (solo DNS): no tocar ni el DNS ni el proxy. Si se quita el
fragmento, se pueden quitar las dos fuentes de la CSP. Antes del cambio,
copia en `/etc/caddy/Caddyfile.antes-t110`.

`'unsafe-inline'` sobrevive sólo en `style-src`, por el bloque `<style>`
de cada una de las tres páginas. Ya no queda ningún atributo `style=`; el
JavaScript cambia estilos con `element.style`, que la CSP no bloquea.

Las letras se sirven desde `img/fuentes/` (`@font-face` en cada página),
sin Google Fonts. Por eso `font-src 'self'` y `style-src` ya no incluye
`fonts.googleapis.com`. **Si alguna página vuelve a cargar una fuente de
otro origen, la tipografía se rompe en silencio**, que es el riesgo real
de `default-src 'none'`. Las directivas no se deducen de la prosa: se
derivan de lo que las páginas cargan de verdad, mirando los `src=`,
`href=` y `url(` de cada fichero.

`img-src 'self'` cubre el favicon y todo lo de `/img/`. `connect-src`
solo hace falta para Cloudflare: ni `js/landing.js` ni `js/legal.js`
hacen `fetch` ni `XMLHttpRequest`.

Comprobación después de cualquier cambio:

    curl -sI https://api.norday.app/privacidad.html | grep -i content-security-policy
    curl -sI https://api.norday.app/api/habitos | grep -i content-security-policy

La primera debe devolver la cabecera; la segunda, nada. Y abrir las
páginas en el navegador con la consola abierta: una directiva que falte
se ve ahí y en ningún otro sitio. En la pestaña Red, `beacon.min.js`
con 200 y `cdn-cgi/rum` con 204 (si hay un bloqueador de anuncios, no
salen: desactivarlo en esa página).

`default-src 'none'` implica que **cualquier cosa nueva que se añada a esas
páginas —un iframe, un vídeo, una fuente de otro origen— se bloqueará en
silencio** hasta que se actualice esta cabecera.

`X-Content-Type-Options` y `X-Frame-Options` las pone Spring Security, no
Caddy: no duplicarlas. Por eso la CSP no lleva `frame-ancestors`.

Al validar: `caddy validate` ejecutado como root puede crear el fichero de
log como root, y entonces el servicio, que corre como `caddy`, no puede
abrirlo y el `reload` falla. Comprobar el propietario del log antes de
recargar.

## La web en `norday.app` (desde el 23-dic-2026, en `norday-web`)

**La web ya no sale de este repo.** Desde el 23-dic-2026 a las 09:16 la sirve Caddy
como ficheros, desde `/var/www/norday-web`, con lo que hay en el repositorio público
[`norday-web`](https://github.com/jgrabalosa/norday-web) (`main`, `f6c8717`). Ni pasa
por Spring ni se despliega con el backend.

- **Publicarla** (en el VPS, como `root`, con los cambios ya en `main`): los comandos,
  en el `README.md` de ese repo. Es `tools/servir/publicar.sh <commit>`: comprueba lo
  que publica y, si algo falla, lo deja como estaba.
- **Su bloque de Caddy** está versionado allí (`tools/servir/norday.app.caddy`): los
  enlaces cortos (`/ig`, `/web`, `/qr`, `/invitar`…), `/linkedin` y `/iphone` (desde
  `/var/www/norday-enlaces`), su CSP y su 404. Aquí no se repite. La API no sale por
  `norday.app`.
- **`norday.app/privacidad.html` y `/eliminar-cuenta.html`** son un 301 a las de
  `api.norday.app`.
- La propiedad de Google Search Console es la del dominio, verificada por un registro
  TXT en Cloudflare: no se borra.

**La landing de `static/` está jubilada, pero sigue dentro del jar**, y no se borra sin
mirar antes dos cosas de `publicar.sh`: `--volver` la vuelve a enseñar en `norday.app`,
y cada publicación pide al backend (`localhost:8080`) las imágenes o letras que usen
`/linkedin` y `/iphone` y no estén en la web nueva.

### Lo que sigue saliendo del backend

- **Las dos páginas legales que valen**: `api.norday.app/privacidad.html` y
  `/eliminar-cuenta.html`. Son las direcciones dadas de alta en Google Play Console y
  las que enlazan la web y las apps: no se cambian sin cambiarlas antes en la consola.
  Se despliegan con el backend.
- `api.norday.app/` y `/index.html` redirigen con un 301 a `https://norday.app/`.
- `staging-api.norday.app/` sigue enseñando la landing vieja.

**Los estáticos pasan al backend sin la cabecera `Origin`.** El navegador pide
siempre las letras de `@font-face` en modo CORS, con `Origin`, aunque
sean del mismo origen. Spring tiene su propia lista de orígenes CORS
(`SecurityConfig`: `http://localhost:8080` y `https://api.norday.app`) y
responde **403** a cualquier otro, sin mirar si la petición es del mismo
sitio. Por eso, en los dos bloques (`api.norday.app` y `staging-api.norday.app`),
las rutas de los estáticos van a un `handle @web` con
`reverse_proxy … { header_up -Origin }`, y el resto (la API) va por
otro `handle` sin tocar. En `api.norday.app`, además, un `handle @raiz`
hace la redirección de `/` y `/index.html`.

Si alguien quita el `header_up -Origin`, las páginas se ven con las letras
del sistema y la consola del navegador enseña los 403. La CSP no tiene
nada que ver. Tampoco se arregla añadiendo orígenes al CORS de Spring:
eso abriría la API, con credenciales, a peticiones desde esas webs.
Se descubrió el 3-nov-2026.

Comprobación después de cualquier cambio (las de la web las hace `publicar.sh`):

    curl -sI https://api.norday.app/ | grep -i -E "^HTTP|^location"
    curl -sI https://api.norday.app/privacidad.html | grep -i -E "^HTTP|content-security-policy"
    curl -sI https://api.norday.app/eliminar-cuenta.html | grep -i "^HTTP"
    curl -s -o /dev/null -w "%{http_code}\n" -H "Origin: https://staging-api.norday.app" https://staging-api.norday.app/img/fuentes/Manrope-Regular.woff2
    curl -sI https://norday.app/privacidad.html | grep -i -E "^HTTP|^location"

La primera, 301 a `https://norday.app/`; las dos páginas legales, 200, con la CSP; la
de la letra, 200 (un 403 es que falta el `header_up -Origin`); y la última, 301 a la de
`api.norday.app`.

## Staging en `staging-api.norday.app` (14-sep-2026)

### Qué hay montado

`norday-backend-staging.service` corre en el VPS y escucha en el 8081, junto
a `norday-backend.service` en el 8080. Los dos escuchan en loopback
(`127.0.0.1:8080`, `127.0.0.1:8081`), no en todas las interfaces.

El Caddyfile tiene dos bloques independientes, uno por dominio. **No heredan
nada el uno del otro**: cada bloque repite sus cabeceras, su
`request_body max_size 1MB` y su `log`. El de staging escribe en
`/var/log/caddy/staging-access.log`, aparte del de producción, para que el
tráfico de pruebas no se mezcle con el real.

### El DNS está en Cloudflare y va sin proxy

La zona `norday.app` la sirven `lucy.ns.cloudflare.com` y
`vicente.ns.cloudflare.com`. Los dos registros A —`api` y `staging-api`—
apuntan a la IP del VPS en modo **DNS only** (nube gris, `cf-proxied:false`
en la exportación de zona).

**Tiene que ser gris.** Con el proxy activado, Cloudflare termina el TLS por
su cuenta, Caddy no puede validar el dominio y no emite certificado. Si
`Resolve-DnsName` devuelve dos IPs que empiezan por `104.`, `172.` o `188.`,
el registro quedó proxificado: hay que apagar la nube antes de tocar Caddy.

Crear el registro antes que el bloque de Caddy, nunca al revés: si Caddy pide
certificado para un nombre que no resuelve, falla contra Let's Encrypt y esos
intentos tienen límite por dominio.

### Staging es público, y se asume

A los siete segundos de emitirse el certificado, un rastreador
(`ForestEngine`) ya había pedido `/favicon.ico` al subdominio. No es una
filtración: cada certificado que emite Let's Encrypt se publica en los registros de
Certificate Transparency, y hay bots que los leen en tiempo real.

Se ha decidido dejarlo público en vez de restringir por IP (la IP doméstica
cambia y el móvil por datos no entraría) o poner autenticación básica de
Caddy (la app móvil tendría que mandarla, y eso toca el cliente).

**La decisión se apoya en una condición: staging no contiene datos reales de
usuarios.** Si algún día se le vuelca un dump de producción para reproducir
un fallo, esta decisión deja de ser válida y hay que restringir el acceso
antes de hacerlo.

### El filtrado de puertos: dos barreras independientes

En el VPS no hay cortafuegos propio: `ufw` está inactivo, `iptables -S`
devuelve las tres políticas en `ACCEPT` sin una sola regla, y `nft` no tiene
ruleset. El cortafuegos del panel de Contabo cierra el 8080 y el 8081 desde
internet.

Desde el 14-sep-2026 ése ya no es el único filtro: los dos backends escuchan
sólo en loopback (ver «Los backends escuchan sólo en loopback»). Aunque
alguien abriera esos puertos en el panel de Contabo, no habría nada
escuchando en la interfaz pública. Antes de ese cambio, el panel era un punto
único: una regla mal tocada dejaba las dos APIs accesibles en HTTP en claro,
saltándose Caddy y con él el HSTS, las cabeceras y el límite de 1 MB.

Se verifica **desde fuera del VPS**, nunca desde dentro (desde dentro siempre
conecta):

    Test-NetConnection -ComputerName api.norday.app -Port 8080
    Test-NetConnection -ComputerName api.norday.app -Port 8081

Lo que importa es la línea `TcpTestSucceeded`, que debe ser `False` en ambos.
Repetir esta comprobación después de cualquier cambio en el panel de Contabo.

### Cómo se comprobó que staging responde de verdad

Un 401 en `/api/habitos` no distingue staging de producción: los dos
devuelven lo mismo sin token. Lo que lo demuestra es que la petición aparezca
en `/var/log/caddy/staging-access.log`, que sólo escribe el bloque nuevo.

    curl -s -o /dev/null -w "%{http_code}\n" https://api.norday.app/
    curl -s -o /dev/null -w "%{http_code}\n" https://staging-api.norday.app/
    curl -s -o /dev/null -w "%{http_code}\n" https://staging-api.norday.app/api/habitos
    tail -3 /var/log/caddy/staging-access.log

Esperado: 301 (a la web), 200, 401 (403 antes del 25-sep-2026), y las dos de staging
en su log.
**Producción se comprueba primero**, antes de mirar el subdominio nuevo.

### Respaldo

Las copias `Caddyfile.antes-*` de entonces se borraron el 25-sep-2026, con staging
sirviendo sin incidencias desde el 14-sep. **`Caddyfile.antes-web-nueva` no se
borra:** la usa `publicar.sh --volver`.
