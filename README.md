# habitos-app — backend de Norday

Backend del ecosistema de apps **Norday**. Da servicio a **Norday Habits**, una
app Android de hábitos con monedas, logros, una mascota que crece (Nori) y
vive en su cuarto, una tienda e identidades visuales; a **Norday Focus**, un
temporizador de concentración, y a **Norday Conocimiento**, píldoras de
divulgación que se consiguen en Match y se guardan en la Biblioteca (en
construcción). Todas las apps del ecosistema comparten este backend, la base de
datos y la cuenta del usuario, incluido el saldo de monedas (en el código y las
tablas, `puntos` y `UsuarioMoneda`).

También sirve las dos páginas legales (política de privacidad y eliminación de
cuenta), en `api.norday.app`, desde `norday-server/src/main/resources/static/`. La
web, `norday.app`, sale de su propio repositorio, `norday-web`; la landing vieja que
queda en esa carpeta está jubilada.

## Stack

Java 21 · Spring Boot 3.5.16 · PostgreSQL · Flyway · Maven multimódulo.
Autenticación con JWT, registro con email, con Google o como invitado,
notificaciones con Firebase Cloud Messaging. Textos en español, inglés y portugués.

## Módulos

| Módulo | Qué contiene |
|---|---|
| `norday-motor/` | El motor común: cuenta, auth, email, notificaciones, las categorías (`com.norday.core`) y monedas, logros, tienda, mascota, el cuarto y las comidas (`com.norday.gamificacion`) |
| `habitos/` | El dominio de Norday Habits: hábitos, registros, ritmo, la siembra de las categorías de serie y sus logros |
| `conocimiento/` | El dominio de Norday Conocimiento: temas y subtemas, Match, la Biblioteca, píldoras, lecturas, medallas, racha, aviso diario, el importador del contenido y los retos con repaso espaciado, apagados |
| `enfoque/` | El dominio de Norday Focus: sesiones de concentración, su resumen y su historial |
| `norday-server/` | El ejecutable: arranque, configuración, textos, estáticos y migraciones |

`habitos`, `conocimiento` y `enfoque` dependen del motor y no se conocen
entre sí: los minutos de una sesión llegan a un hábito por un puerto del
motor (`DestinoMinutos`). El motor no conoce ningún dominio: Maven lo impone,
porque no declara dependencias hacia ellos.

## Repos relacionados

- [`habitos_app_mobile`](https://github.com/jgrabalosa/habitos_app_mobile) — la app Android de Norday Habits (Flutter)
- [`norday_flutter_core`](https://github.com/jgrabalosa/norday_flutter_core) — el paquete Flutter común a las apps de Norday
- [`conocimiento_app_mobile`](https://github.com/jgrabalosa/conocimiento_app_mobile) — la app de Norday Conocimiento (Flutter)
- [`enfoque_app_mobile`](https://github.com/jgrabalosa/enfoque_app_mobile) — la app Android de Norday Focus (Flutter)
- [`norday-web`](https://github.com/jgrabalosa/norday-web) — la web, `norday.app`

## Compilar

1. Copiar `norday-server/src/main/resources/application.properties.example`
   a `application.properties` en la misma carpeta y rellenarlo. No se
   versiona.
2. Crear la base de datos de los tests. El build **no** se salta los tests,
   así que sin ella no compila:

   ```bash
   psql -U postgres -c "CREATE USER norday_test WITH PASSWORD 'norday_test';"
   psql -U postgres -c "CREATE DATABASE habitos_db_test OWNER norday_test;"
   ```

3. `./mvnw clean package` (en Windows, `mvnw.cmd clean package`).

## Documentación

- [`CLAUDE.md`](CLAUDE.md) — arquitectura, reglas obligatorias y lecciones aprendidas
- [`docs/funcionamiento/`](docs/funcionamiento/) — un tema por fichero; cuál leer antes de tocar cada parte, en el `CLAUDE.md`
- [`docs/Logicas/03-calculos-y-logica.md`](docs/Logicas/03-calculos-y-logica.md) — ritmo, puntos, experiencia, logros, catálogo de la tienda y «Bloqueos»
- [`docs/Logicas/04-modelo-entidad-relacion.md`](docs/Logicas/04-modelo-entidad-relacion.md) — modelo de datos
- [`docs/Logicas/05-diagramas-uml.md`](docs/Logicas/05-diagramas-uml.md) — diagramas de clases y flujos
- [`docs/despliegue.md`](docs/despliegue.md) — producción y staging, y cómo se
  carga el contenido de Norday Conocimiento, que vive en un repositorio privado
- [`docs/backups.md`](docs/backups.md) — copias de la base de datos y restauración
- [`docs/ordenador-servidor.md`](docs/ordenador-servidor.md) — las máquinas de trabajo y el agente Hermes
- [`docs/decisiones/`](docs/decisiones/) — decisiones con alternativas descartadas
