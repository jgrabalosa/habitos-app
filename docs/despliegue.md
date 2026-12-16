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
commit del remoto. **Compila `main`** (desde el 15-dic-2026, tras la salida
de la 2.0; del 1 al 15-dic compiló la rama de prueba `wip-prueba-1dic`). Para
probar otra rama, la misma receta con su nombre, y después de vuelta a `main`:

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

- **`habitos_db_test`**, con `norday_test` como dueño (ver `CLAUDE.md`,
  «Tests»).
- **Conexiones libres en Postgres.** Cada contexto de test guarda su pool
  (hasta 5) y la suite levanta varios; con el servicio que se despliega
  todavía vivo, sus conexiones también cuentan. Si salta «remaining connection
  slots are reserved», no se reintenta con `-DskipTests`: se mira qué tiene
  conexiones abiertas (`SELECT datname, count(*) FROM pg_stat_activity GROUP
  BY datname;`).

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
día. `/dashboard` y `/semana` se retiraron en T-039 y ya no se piden.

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

## La salida de la 2.0 de Habits: producción de la V33 a la V49

_Al día el 12-dic-2026. Producción está en la **V33** (`39d184b`, la 1.4.0 y
T-110); staging, en la **V49** desde el 12-dic. La 2.0 lleva **dieciséis
migraciones** de golpe. El despliegue conjunto anterior (1.3.0, V21 a V30) y la
vuelta a un jar anterior a la V24 están en la historia de git._

| Migración | Qué hace |
|---|---|
| V34 | los precios nuevos de la tienda (rebalanceo, con la condición del precio viejo) |
| V35 | `comidas_dia`: como mucho tres comidas al día |
| V36 | `producto.fecha_alta` (las novedades de la tienda) |
| V37 | las bayas del bosque (`COMIDA_BASICA`) |
| V38 a V41 | Norday Conocimiento (temario, tarjetas y retos, repaso y su fila de `version_app`) |
| V42 | el tope de monedas de Norday Focus |
| V43 | los sitios de la casa |
| V44 | el secreto del invitado (la cuenta de invitado) |
| V45 | `comida_probada` (el libro de comidas), con las bayas marcadas a quien ya dio de comer |
| V46 | las casillas del cuarto (los 22 objetos de la casa: 9 básicos a 0 y 13 de Brote) |
| V47 | `usuario_app` (qué apps usa cada usuario, con relleno) y las series de logros (`serie`, `escalon`, `medalla`) |
| V48 | **retira la racha**: borra la tabla `racha` y cuatro columnas de `reversion_registro`. **Sin vuelta atrás** |
| V49 | las etiquetas propias de Norday Focus (`etiqueta_enfoque`, `sesion_enfoque.etiqueta_ref`) |
| V50 | categorías comunes (D-122): `categoria.archivada`; en `sesion_enfoque`, `categoria_ref`, `modo`, `valoracion` y `nota`; **las etiquetas pasan a categorías y la tabla `etiqueta_enfoque` se borra** (con la copia de seguridad de siempre antes) |

**Cómo se hace** (con el sí de Quim en cada paso; el orden entero, en el
`ROADMAP` del proyecto, «La salida de la 2.0»):

1. Los PR del backend a `main`, en orden de migración (las ramas y PR, en el
   `ROADMAP`), y `mvn clean test` verde sobre `main` en un clon limpio.
2. **Antes de tocar producción:** `/root/backup_bd.sh`, y un volcado aparte de
   la tabla `racha` (la V48 la borra):
   `sudo -u postgres pg_dump -d habitos_db -t racha -Fc -f /root/backups/racha_antes_v48.dump`.
3. La línea base de contrato (abajo) contra producción, antes y después.
4. El procedimiento de producción de arriba. Al arrancar, en el log: las
   dieciséis migraciones («Migrating schema … to version 49») y «Started
   NordayApplication»; después, `flyway_schema_history` con la 49 y un `curl`
   (401).
5. El arte de producción (el cuarto y las comidas) **antes** de publicar en
   Play: `publicar_arte.py --casa` y `--comidas` con el manifiesto de
   producción.
6. **Vuelta atrás:** con la V48 aplicada, no se vuelve a un jar anterior; si
   algo falla, se arregla hacia delante o se restaura el backup del paso 2
   (`docs/backups.md`).

**Lo de Norday Focus** (T-230, T-232 y la salida de Focus) **no va en esta
salida**: va después, con su propia APK.

## Las prendas de Nori (N-13): antes de desplegar y al volver atrás

`CatalogoGamificacionInitializer` siembra las cuatro prendas
(`PRENDA_GORRO_LANA`, `PRENDA_BUFANDA`, `PRENDA_GORRO_NOEL`,
`PRENDA_TRAJE_NOEL`) con su oferta en el primer arranque que las vea. La
oferta empieza el día anterior al del despliegue, en UTC: **desde ese día
las compra cualquier app con el core 0.56.0** (los testers incluidos). En
producción, desplegar el día de la salida.

**Antes de desplegar**, en staging y en producción (usuario `postgres`, en
el VPS): una prenda que ya exista no se toca, así que si alguna se metió a
mano (sin `version_minima_core`, sin colección, con otro precio o inactiva)
se quedaría así.

```sql
SELECT producto_id, codigo, activo, origen_app, coleccion, version_minima_core, precio
FROM producto WHERE codigo LIKE 'PRENDA_%';
SELECT o.* FROM oferta o JOIN producto p ON p.producto_id = o.producto_id
WHERE p.codigo LIKE 'PRENDA_%';
```

Lo esperado antes del primer despliegue: ninguna fila.

**Volver a un jar anterior a N-13 retira las prendas para siempre.** Ese jar
no las tiene en su lista y las pone `activo = false` al arrancar; al volver a
avanzar, el jar nuevo ve que existen y no las reactiva. Si pasa, justo
después de arrancar otra vez el jar nuevo:

```sql
UPDATE producto SET activo = true WHERE codigo LIKE 'PRENDA_%';
```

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

Las tres instrumentales de Norday Focus van por el mismo `/arte/`, en
`sonidos/` y con su propio manifiesto, `manifiesto-sonidos-v1.json` (el del
arte, `manifiesto-v1.json`, no se toca). **El Caddyfile no cambia:** el
manifiesto casa con `@manifiesto` (5 minutos) y los `.opus`, con la huella del
fichero en el nombre, con `@fichero` (un año, inmutables).

- **Salen de `tool/publicar_sonidos.py` de Focus** (`enfoque_app_mobile`): se
  genera en el PC, fuera de los repos, se copia con `scp` a `/root/` y de ahí,
  como `root`, a la carpeta: **primero los `.opus` y después el manifiesto**,
  para que nunca apunte a un fichero que no está. Primero staging y, con el sí
  de Quim, producción con la misma salida. **En staging desde el 12-dic-2026 y
  en producción desde el 16-dic** (la salida del script, en
  `/root/musica-focus/`):

  ```bash
  install -d -m 755 /var/www/norday-arte/sonidos
  install -m 644 /root/musica-focus/sonidos/*.opus /var/www/norday-arte/sonidos/
  install -m 644 /root/musica-focus/manifiesto-sonidos-v1.json /var/www/norday-arte/
  ```
- **No se enlazan desde ningún sitio** (ni la web ni nada público): la
  licencia de Pixabay deja usarlas dentro de la app, no ofrecer los archivos
  para descargar. La dirección solo la conoce la app, por el manifiesto. Sin
  `browse`, `/arte/sonidos/` da 404. **Ningún `.opus` de música entra en un
  repo.**
- Comprobar desde fuera, tras subir:

  ```bash
  curl -sI https://api.norday.app/arte/manifiesto-sonidos-v1.json | grep -i -E "^HTTP|cache-control|content-type"
  curl -sI https://api.norday.app/arte/sonidos/ | grep -i "^HTTP"
  curl -sI https://api.norday.app/arte/sonidos/focus_instrumental_piano.d7859885.opus | grep -i -E "^HTTP|cache-control"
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
respuestas JSON de la API no pinta nada. Está en los tres bloques
(`api.norday.app`, `staging-api.norday.app` y, desde el 3-nov-2026,
`norday.app`), porque los tres sirven los mismos estáticos.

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

**Cloudflare Web Analytics (T-110, 2-dic-2026).** Las tres páginas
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

`img-src 'self'` cubre el favicon, los iconos de `/img/`, Nori
(`img/nori/*.webp`), la insignia de Google Play y el QR. `connect-src`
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

`default-src 'none'` implica que **cualquier cosa nueva que se añada a la
landing —un iframe, un vídeo, una fuente de otro origen— se bloqueará en
silencio** hasta que se actualice esta cabecera.

`X-Content-Type-Options` y `X-Frame-Options` las pone Spring Security, no
Caddy: no duplicarlas. Por eso la CSP no lleva `frame-ancestors`.

Al validar: `caddy validate` ejecutado como root puede crear el fichero de
log como root, y entonces el servicio, que corre como `caddy`, no puede
abrirlo y el `reload` falla. Comprobar el propietario del log antes de
recargar.

## La web en `norday.app` (3-nov-2026)

La landing y las dos páginas legales viven en
`norday-server/src/main/resources/static/` y las sirve el backend de
producción, empaquetadas en el jar. No hay otra copia: se despliegan con
el backend.

`norday.app` es la dirección pública de la web. Su bloque de Caddy lo
resuelve todo dentro de un `route`, en este orden:

1. Los enlaces cortos (`/ig`, `/threads`, `/web`, `/qr`, `/descargar`…):
   un `redir` 302 a la ficha de Google Play con sus UTM. `/web` es la
   insignia de la landing y `/qr`, su QR. Desde el 15-nov-2026, también
   `/invitar`, el enlace que comparte la app al invitar a un amigo:
   `referrer=utm_source%3Dcompartir%26utm_medium%3Dapp%26utm_campaign%3Dinvitar`,
   y a `/iphone` si llega desde un iPhone.
2. `/linkedin`: una página propia, servida desde `/var/www/norday-enlaces`.
   Desde el 15-nov-2026, `/robots.txt` y `/sitemap.xml` salen de la misma
   carpeta, con un `handle @seo`, para Google Search Console (la propiedad
   de dominio `norday.app`, verificada por un registro TXT en Cloudflare
   que no se borra). Así no se añaden rutas al `permitAll` del backend.
3. La web: `reverse_proxy` al backend de producción **sólo** para `/`,
   `/index.html`, `/privacidad.html`, `/eliminar-cuenta.html`,
   `/favicon.ico`, `/img/*` y `/js/*`. La API no sale por `norday.app`.
4. Todo lo demás: `redir *` a Google Play.

`api.norday.app/` y `/index.html` redirigen con un 301 a
`https://norday.app/`. `api.norday.app/privacidad.html` y
`/eliminar-cuenta.html` se siguen sirviendo ahí, porque son las
direcciones dadas de alta en Google Play Console: no se cambian sin
cambiarlas antes en la consola. `og:url` y `og:image` de la landing
apuntan a `norday.app`.

**Datos estructurados (T-010).** La landing lleva en el `<head>` un único
bloque JSON-LD (`SoftwareApplication`, `Person` y `FAQPage`) para buscadores.
Las preguntas del bloque y las visibles de «Preguntas» van juntas: si se
cambia una, hay que cambiar la otra, y `LandingDatosEstructuradosTest` falla si no.

**La web pasa al backend sin la cabecera `Origin`.** El navegador pide
siempre las letras de `@font-face` en modo CORS, con `Origin`, aunque
sean del mismo origen. Spring tiene su propia lista de orígenes CORS
(`SecurityConfig`: `http://localhost:8080` y `https://api.norday.app`) y
responde **403** a cualquier otro, sin mirar si la petición es del mismo
sitio. Por eso, en los tres bloques (`norday.app`, `api.norday.app` y
`staging-api.norday.app`), las rutas de la web van a un `handle @web`
con `reverse_proxy … { header_up -Origin }`, y el resto (la API) va por
otro `handle` sin tocar. En `api.norday.app`, además, un `handle @raiz`
hace la redirección de `/` y `/index.html`.

Si alguien quita el `header_up -Origin`, la web se ve con las letras
del sistema y la consola del navegador enseña los 403. La CSP no tiene
nada que ver. Tampoco se arregla añadiendo orígenes al CORS de Spring:
eso abriría la API, con credenciales, a peticiones desde esas webs.
Se descubrió el 3-nov-2026 al desplegar la web.

Comprobación después de cualquier cambio:

    curl -sI https://norday.app/ | grep -i -E "^HTTP|content-security-policy"
    curl -s -o /dev/null -w "%{http_code}\n" -H "Origin: https://norday.app" https://norday.app/img/fuentes/Manrope-Regular.woff2
    curl -sI https://norday.app/api/habitos | grep -i -E "^HTTP|^location"
    curl -sI https://api.norday.app/ | grep -i -E "^HTTP|^location"
    curl -sI https://api.norday.app/privacidad.html | grep -i "^HTTP"
    curl -sI https://norday.app/robots.txt | grep -i "^HTTP"
    curl -sI https://norday.app/sitemap.xml | grep -i "^HTTP"
    curl -sI https://norday.app/invitar | grep -i -E "^HTTP|^location"

La primera, 200 con la CSP; la de la letra, 200 (un 403 es que falta el
`header_up -Origin`); la de `/api/habitos`, 302 a Google Play (la API no
sale por `norday.app`); la de `api.norday.app/`, 301 a
`https://norday.app/`; la de `privacidad.html`, 200; `robots.txt` y
`sitemap.xml`, 200; y `/invitar`, 302 a Google Play con su `referrer`.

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
(`ForestEngine`, 167.172.43.159) ya había pedido `/favicon.ico` al
subdominio. No es una filtración: cada certificado que emite Let's Encrypt se
publica en los registros de Certificate Transparency, y hay bots que los leen
en tiempo real.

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

Esperado: 200, 200, 401 (403 antes del 25-sep-2026), y las tres peticiones
en el log de staging.
**Producción se comprueba primero**, antes de mirar el subdominio nuevo.

### Respaldo

Las copias `Caddyfile.antes-*` se borraron el 25-sep-2026, con staging
sirviendo sin incidencias desde el 14-sep.
