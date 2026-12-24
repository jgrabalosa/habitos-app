# Los estáticos del backend: ahí no se trabaja

Movido desde `CLAUDE.md` (T-005a).

**La web de Norday (`norday.app`) no está aquí**: desde el 23-dic-2026 sale del
repositorio [`norday-web`](https://github.com/jgrabalosa/norday-web), servida por Caddy
(`docs/despliegue.md`, «La web en `norday.app`»). Lo que se cambie en la landing de
`static/` no lo ve nadie en `norday.app`.

En `norday-server/src/main/resources/static/` quedan:

- **Las dos páginas legales** (`privacidad.html`, `eliminar-cuenta.html`), con
  `js/legal.js`: **las que valen**, en `api.norday.app`. Son lo único que se toca, y se
  despliega con el backend.
- **La landing jubilada** (`index.html`, `js/landing.js`). Sigue en el jar porque
  volver a la web de antes depende de ella; no se borra ni se arregla. Dos tests la
  miran (`LandingDatosEstructuradosTest`: su bloque JSON-LD y las preguntas visibles,
  iguales; `LandingNoriEsperandoTest`).
- `favicon.ico` y, en `img/`, las imágenes y las letras, que usan las dos legales y la
  landing.

El dashboard web antiguo —`app.html`, `login.html`, `habito.html`,
`habito-detalle.html`, `logros.html` y sus `js/` y `css/`— se borró el
12-sep-2026. No lo enlazaba nadie, no se tocaba desde agosto, y seguía
servido en producción: un `login.html` vivo que guardaba el token en
`localStorage`.

**Regla permanente: fuera de las páginas legales, ahí no se trabaja.** Ni arreglos,
ni refactors, ni "aprovechar que estamos". Si algún día hace falta la aplicación en
formato web, se empieza de cero y en su sitio, no reanimando esto.

Consecuencias prácticas:

- No se añaden rutas nuevas al `permitAll` de `SecurityConfig` para servir
  páginas. Las que hay son las que hay.
- Los estáticos no llevan JavaScript en línea: lo impide la CSP de Caddy
  (`script-src 'self'`, sin hashes). Cualquier `<script>` en línea o atributo
  `onclick` nuevo se bloqueará en el navegador.
- Al cambiar un DTO de entrada, el único cliente que queda es la aplicación
  móvil, incluida **la APK ya instalada en los dispositivos**. La web ya no
  cuenta como cliente del contrato.
