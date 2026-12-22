package com.norday.conocimiento.contenido;

import com.norday.conocimiento.contenido.LectorTarjetas.TarjetaMarcada;
import com.norday.conocimiento.model.TipoFuente;
import com.norday.conocimiento.model.TipoPildora;
import com.norday.conocimiento.model.TipoTarjeta;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.representer.Representer;
import org.yaml.snakeyaml.resolver.Resolver;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Una lectura de la carpeta, con su propio estado: nada se comparte entre llamadas. */
final class LecturaContenido {

    private static final int KB = 1024;
    private static final int MAX_TEXTO = 200 * KB;
    private static final int MAX_SVG = 64 * KB;
    private static final int MAX_JSON = 256 * KB;
    private static final Pattern CODIGO = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final Pattern NOMBRE_MD = Pattern.compile("^(\\d{2,4})-[a-z0-9]+(-[a-z0-9]+)*\\.md$");
    private static final Pattern NOMBRE_RECURSO = Pattern.compile("^[a-z0-9-]+\\.(svg|json)$");
    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern APLICAR_HOY = Pattern.compile("(?m)^\\*\\*Cómo aplicarlo hoy:\\*\\*");
    private static final Set<String> LICENCIAS = Set.of("texto-propio", "cc-by", "cc0", "dominio-publico");
    private static final Set<String> ESTRUCTURAS = Set.of("historia", "mito-refutacion", "pregunta-respuesta",
            "autores-chocan", "experimento-mental");
    private static final Set<String> VISUALES = Set.of("ninguno", "linea-tiempo", "comparacion", "causa-efecto",
            "proceso", "espectro", "esquema", "grafico");
    private static final Set<String> VOCES = Set.of("voz-quim", "voz-ia");
    private static final int SIN_TOPE = Integer.MAX_VALUE;

    private final Path carpeta;
    private final List<Problema> problemas = new ArrayList<>();
    /** Los problemas que un borrador no rebaja a aviso: YAML ilegible y códigos repetidos. */
    private final Set<Problema> firmes = new HashSet<>();
    private final Set<String> borradores = new HashSet<>();
    /** Los {@code codigo} legibles de todos los borradores, con problemas o sin ellos. */
    private final Set<String> codigosEnBorrador = new LinkedHashSet<>();
    /** Dibujo o animación (relativo a la carpeta) → píldoras que lo usan. */
    private final Map<String, Set<String>> usos = new HashMap<>();
    private final Map<String, String> contenidos = new HashMap<>();
    private final Set<String> revisados = new HashSet<>();

    private final List<RamaLeida> ramas = new ArrayList<>();
    private final List<FuenteLeida> fuentes = new ArrayList<>();
    private final List<RutaLeida> rutas = new ArrayList<>();
    private final List<PildoraLeida> pildoras = new ArrayList<>();
    private final Set<String> codigosDeRama = new LinkedHashSet<>();
    private final Set<String> codigosDeFuente = new HashSet<>();
    private final Map<String, String> rutasPorCodigo = new HashMap<>();
    private final Map<String, String> pildorasPorCodigo = new HashMap<>();
    private final Map<String, String> retosPorCodigo = new HashMap<>();
    private int aprobadas;

    LecturaContenido(Path carpeta) {
        this.carpeta = carpeta;
    }

    ContenidoLeido leer() {
        if (!Files.isDirectory(carpeta)) {
            error(".", null, "la carpeta de contenido no existe o no es una carpeta: " + carpeta);
            throw new ContenidoInvalidoException(problemas);
        }
        leerRamas();
        leerFuentes();
        leerRutas();
        if (aprobadas == 0) {
            error(".", null, "no hay ninguna píldora aprobada: ¿es esta la carpeta del contenido?");
        }
        rebajarLosBorradores();
        if (problemas.stream().anyMatch(p -> p.gravedad() == Gravedad.ERROR)) {
            throw new ContenidoInvalidoException(problemas);
        }
        return new ContenidoLeido(List.copyOf(ramas), List.copyOf(fuentes), List.copyOf(rutas),
                List.copyOf(pildoras), Set.copyOf(codigosEnBorrador), List.copyOf(problemas));
    }

    // ---------------------------------------------------------------- ramas

    private void leerRamas() {
        String rel = "ramas.yaml";
        Path ruta = carpeta.resolve(rel);
        if (!Files.exists(ruta, LinkOption.NOFOLLOW_LINKS)) {
            error(rel, null, "falta ramas.yaml");
            return;
        }
        Map<?, ?> raiz = cargarYaml(rel, 0);
        if (raiz == null) {
            return;
        }
        Mapa m = new Mapa(rel, "", raiz);
        List<Object> lista = m.lista("ramas", true);
        if (lista != null && lista.isEmpty()) {
            error(rel, "ramas", "tiene que haber al menos una rama");
        }
        Map<String, Integer> posicionDeCodigo = new HashMap<>();
        Map<Integer, Integer> posicionDeOrden = new HashMap<>();
        for (int i = 0; lista != null && i < lista.size(); i++) {
            String campo = "ramas[" + i + "]";
            Mapa r = m.elemento(lista.get(i), campo);
            if (r == null) {
                continue;
            }
            String codigo = r.codigo("codigo", 50);
            String nombre = r.texto("nombre", true, 100);
            String descripcion = r.texto("descripcion", false, 200);
            String color = r.texto("color", false, 7);
            if (color != null && !COLOR.matcher(color).matches()) {
                r.error("color", "tiene que ser \"#RRGGBB\", entre comillas");
            }
            String icono = r.texto("icono", false, 50);
            Integer orden = r.entero("orden", true, 1, SIN_TOPE);
            r.terminar();
            if (codigo != null) {
                codigosDeRama.add(codigo);
                Integer antes = posicionDeCodigo.put(codigo, i);
                if (antes != null) {
                    firme(rel, campo + ".codigo", "código repetido: ya está en ramas[" + antes + "] de este mismo fichero");
                }
            }
            if (orden != null) {
                Integer antes = posicionDeOrden.put(orden, i);
                if (antes != null) {
                    error(rel, campo + ".orden", "orden repetido: ya lo tiene ramas[" + antes + "]");
                }
            }
            if (codigo != null && nombre != null && orden != null) {
                ramas.add(new RamaLeida(codigo, nombre, descripcion, color, icono, orden));
            }
        }
        m.terminar();
    }

    // -------------------------------------------------------------- fuentes

    private void leerFuentes() {
        Path dir = carpeta.resolve("fuentes");
        if (!Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        for (Path entrada : listar(dir, "fuentes")) {
            String nombre = entrada.getFileName().toString();
            String rel = "fuentes/" + nombre;
            if (Files.isDirectory(entrada, LinkOption.NOFOLLOW_LINKS) || !nombre.endsWith(".yaml")) {
                error(rel, null, "dentro de fuentes/ solo caben ficheros .yaml");
                continue;
            }
            String codigoDelFichero = nombre.substring(0, nombre.length() - ".yaml".length());
            codigosDeFuente.add(codigoDelFichero);
            Map<?, ?> raiz = cargarYaml(rel, 0);
            if (raiz == null) {
                continue;
            }
            Mapa m = new Mapa(rel, "", raiz);
            String codigo = m.codigo("codigo", 100);
            if (codigo != null && !codigo.equals(codigoDelFichero)) {
                m.error("codigo", "tiene que ser igual que el nombre del fichero («" + codigoDelFichero + "»)");
            }
            TipoFuente tipo = null;
            String tipoTexto = m.opcion("tipo", true, Set.of("libro", "paper", "dominio-publico"));
            if (tipoTexto != null) {
                tipo = TipoFuente.valueOf(tipoTexto.toUpperCase(Locale.ROOT).replace('-', '_'));
            }
            String titulo = m.texto("titulo", true, 300);
            String autor = m.texto("autor", false, 200);
            Integer anio = m.entero("anio", false, 1, SIN_TOPE);
            String url = m.https("url", 500);
            String licencia = m.texto("licencia", false, 30);
            m.terminar();
            if (codigo != null && tipo != null && titulo != null) {
                fuentes.add(new FuenteLeida(codigo, tipo, titulo, autor, anio, url, licencia));
            }
        }
    }

    // --------------------------------------------------------------- rutas

    private void leerRutas() {
        Path dir = carpeta.resolve("rutas");
        if (!Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        for (Path rama : listar(dir, "rutas")) {
            String nombre = rama.getFileName().toString();
            String rel = "rutas/" + nombre;
            if (!esCarpeta(rama, rel)) {
                continue;
            }
            if (!codigosDeRama.contains(nombre)) {
                error(rel, null, "la rama «" + nombre + "» no está en ramas.yaml");
            }
            Map<Integer, String> ordenesDeRuta = new HashMap<>();
            for (Path ruta : listar(rama, rel)) {
                String relRuta = rel + "/" + ruta.getFileName();
                if (esCarpeta(ruta, relRuta)) {
                    leerRuta(ruta, relRuta, nombre, ordenesDeRuta);
                }
            }
        }
    }

    /** Dentro de rutas/ y de cada rama solo van carpetas. */
    private boolean esCarpeta(Path p, String rel) {
        if (Files.isSymbolicLink(p)) {
            error(rel, null, "es un enlace simbólico: no se sigue");
            return false;
        }
        if (!Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
            error(rel, null, "aquí solo caben carpetas (rutas/<rama>/<ruta>/)");
            return false;
        }
        return true;
    }

    private record NivelEn(int orden, String fichero, int nivel) {}

    private void leerRuta(Path dir, String relDir, String ramaCodigo, Map<Integer, String> ordenesDeRuta) {
        String rutaCodigo = dir.getFileName().toString();
        String relRutaYaml = relDir + "/ruta.yaml";

        // Lo que hay en la carpeta.
        Map<String, Path> recursos = new TreeMap<>();
        Map<Integer, String> pildorasPorOrden = new TreeMap<>();
        List<Path> ficherosMd = new ArrayList<>();
        boolean hayRutaYaml = false;
        for (Path f : listar(dir, relDir)) {
            String nombre = f.getFileName().toString();
            String rel = relDir + "/" + nombre;
            boolean esDir = Files.isDirectory(f, LinkOption.NOFOLLOW_LINKS);
            if (!esDir && nombre.equals("ruta.yaml")) {
                hayRutaYaml = true;
            } else if (!esDir && nombre.endsWith(".md")) {
                if (!NOMBRE_MD.matcher(nombre).matches()) {
                    error(rel, null, "una píldora se llama NN-nombre.md (p. ej. 01-pan-duro.md)");
                } else {
                    ficherosMd.add(f);
                }
            } else if (!esDir && (nombre.endsWith(".svg") || nombre.endsWith(".json"))) {
                if (!NOMBRE_RECURSO.matcher(nombre).matches()) {
                    error(rel, null, "el nombre de un dibujo o una animación lleva solo minúsculas, cifras y guiones");
                } else {
                    recursos.put(nombre, f);
                }
            } else {
                aviso(rel, null, "no es ni ruta.yaml, ni una píldora (.md), ni un dibujo (.svg), ni una animación (.json): se ignora");
            }
        }

        // La ruta.
        if (!hayRutaYaml) {
            error(relDir, null, "la carpeta de la ruta no tiene ruta.yaml");
        } else {
            leerRutaYaml(relRutaYaml, rutaCodigo, ramaCodigo, ordenesDeRuta);
        }

        // Sus píldoras.
        List<NivelEn> niveles = new ArrayList<>();
        for (Path md : ficherosMd) {
            String nombre = md.getFileName().toString();
            String rel = relDir + "/" + nombre;
            Matcher nn = NOMBRE_MD.matcher(nombre);
            nn.matches();
            int orden = Integer.parseInt(nn.group(1));
            if (orden < 1) {
                error(rel, null, "el número NN tiene que ser 1 o más");
            }
            String otra = pildorasPorOrden.put(orden, rel);
            if (otra != null) {
                error(rel, null, "dos píldoras con el mismo número " + nn.group(1) + ": también " + otra);
            }
            Integer nivel = leerPildora(md, rel, relDir, ramaCodigo, rutaCodigo, orden, recursos);
            if (nivel != null) {
                niveles.add(new NivelEn(orden, rel, nivel));
            }
        }
        if (ficherosMd.isEmpty() && hayRutaYaml) {
            aviso(relRutaYaml, null, "la ruta no tiene ninguna píldora");
        }
        niveles.sort(Comparator.comparingInt(NivelEn::orden));
        for (int i = 1; i < niveles.size(); i++) {
            if (niveles.get(i).nivel() < niveles.get(i - 1).nivel()) {
                aviso(niveles.get(i).fichero(), "nivel", "baja de nivel " + niveles.get(i - 1).nivel()
                        + " a " + niveles.get(i).nivel() + " al avanzar en la ruta");
            }
        }
        for (String nombre : recursos.keySet()) {
            if (!usos.containsKey(relDir + "/" + nombre)) {
                aviso(relDir + "/" + nombre, null, "ninguna píldora lo usa");
            }
        }
    }

    private void leerRutaYaml(String rel, String carpetaRuta, String ramaCodigo, Map<Integer, String> ordenes) {
        Map<?, ?> raiz = cargarYaml(rel, 0);
        if (raiz == null) {
            return;
        }
        Mapa m = new Mapa(rel, "", raiz);
        String codigo = m.codigo("codigo", 100);
        if (codigo != null && !codigo.equals(carpetaRuta)) {
            m.error("codigo", "tiene que ser igual que el nombre de su carpeta («" + carpetaRuta + "»)");
        }
        String titulo = m.texto("titulo", true, 200);
        String descripcion = m.texto("descripcion", false, 500);
        Integer orden = m.entero("orden", true, 1, SIN_TOPE);
        m.terminar();
        if (codigo != null) {
            String otra = rutasPorCodigo.putIfAbsent(codigo, rel);
            if (otra != null) {
                firme(rel, "codigo", "código repetido: la ruta «" + codigo + "» ya está en " + otra);
            }
        }
        if (orden != null) {
            String otra = ordenes.putIfAbsent(orden, rel);
            if (otra != null) {
                error(rel, "orden", "orden repetido en la rama: lo tiene también " + otra);
            }
        }
        if (codigo != null && titulo != null && orden != null) {
            rutas.add(new RutaLeida(codigo, ramaCodigo, titulo, descripcion, orden));
        }
    }

    // ------------------------------------------------------------ píldoras

    /** @return su nivel, si se pudo leer. */
    private Integer leerPildora(Path md, String rel, String relDir, String ramaCodigo, String rutaCodigo, int orden,
                                Map<String, Path> recursos) {
        String texto = leerTexto(md, rel, MAX_TEXTO);
        if (texto == null) {
            return null;
        }
        String[] lineas = texto.split("\n", -1);
        int cierre = -1;
        if (lineas[0].stripTrailing().equals("---")) {
            for (int i = 1; i < lineas.length && cierre < 0; i++) {
                if (lineas[i].stripTrailing().equals("---")) {
                    cierre = i;
                }
            }
        }
        if (cierre < 0) {
            firme(rel, null, "tiene que empezar por una cabecera entre dos líneas «---»");
            return null;
        }
        String cabecera = String.join("\n", List.of(lineas).subList(1, cierre));
        String cuerpo = String.join("\n", List.of(lineas).subList(cierre + 1, lineas.length));
        // La cabecera empieza en la segunda línea del fichero.
        Map<?, ?> datos = parsearYaml(cabecera, rel, 1);
        if (datos == null) {
            return null;
        }
        Mapa m = new Mapa(rel, "", datos);

        String codigo = m.codigo("codigo", 100);
        Integer version = m.entero("version", true, 1, SIN_TOPE);
        String estadoTexto = m.opcion("estado", true, Set.of("borrador", "aprobada", "retirada"));
        EstadoContenido estado = estadoTexto == null ? null
                : EstadoContenido.valueOf(estadoTexto.toUpperCase(Locale.ROOT));
        if (estado == EstadoContenido.BORRADOR) {
            borradores.add(rel);
            if (codigo == null || m.hayError("codigo")) {
                // Sin su código no se sabe si ya está cargada: quien importa podría retirarla por error.
                firme(rel, "codigo", "un borrador necesita un código legible y válido: sin él no se sabe si ya está cargado");
            } else {
                codigosEnBorrador.add(codigo);
            }
        } else if (estado == EstadoContenido.APROBADA) {
            aprobadas++;
        }
        Integer nivel = m.entero("nivel", true, 1, 3);
        String tipoTexto = m.opcion("tipo", true, Set.of("concepto", "hilo"));
        TipoPildora tipo = tipoTexto == null ? null : TipoPildora.valueOf(tipoTexto.toUpperCase(Locale.ROOT));
        String hilo = m.texto("hilo", false, 100);
        if (tipo == TipoPildora.HILO && hilo == null && !m.hayError("hilo")) {
            m.error("hilo", "falta: las de tipo hilo dicen de qué capítulo salen");
        } else if (tipo == TipoPildora.CONCEPTO && hilo != null) {
            m.error("hilo", "en las de concepto no va");
        }
        String titulo = m.texto("titulo", true, 200);
        String gancho = m.texto("gancho", true, 300);
        if (gancho != null && LectorTarjetas.palabras(gancho) > 15) {
            aviso(rel, "gancho", "tiene " + LectorTarjetas.palabras(gancho) + " palabras; mejor hasta 15");
        }
        Integer minutos = m.entero("minutos", true, 1, 10);
        String licencia = m.opcion("licencia", true, LICENCIAS);
        String estructura = m.opcion("estructura", false, ESTRUCTURAS);
        String visual = m.opcion("visual", false, VISUALES);
        String mito = m.texto("mito", false, 300);
        String hechoPor = m.texto("hecho_por", false, 30);
        String juicio = m.texto("juicio", false, 30);
        String imagenUrl = m.https("imagen_url", 500);
        List<String> fuentesPildora = m.textos("fuentes", true, 1, SIN_TOPE, 100);
        if (fuentesPildora != null) {
            Set<String> vistas = new HashSet<>();
            for (int i = 0; i < fuentesPildora.size(); i++) {
                String f = fuentesPildora.get(i);
                if (!vistas.add(f)) {
                    m.error("fuentes[" + i + "]", "fuente repetida: «" + f + "»");
                } else if (!codigosDeFuente.contains(f)) {
                    m.error("fuentes[" + i + "]", "no existe fuentes/" + f + ".yaml");
                }
            }
        }
        List<String> autores = m.textos("autores", false, 0, SIN_TOPE, 200);
        AudioLeido audio = leerAudio(m);
        List<RetoLeido> retos = leerRetos(m, rel);
        m.ignorar("procedencia");
        m.ignorar("revision");
        m.terminar();

        if (codigo != null) {
            String otra = pildorasPorCodigo.putIfAbsent(codigo, rel);
            if (otra != null) {
                firme(rel, "codigo", "código repetido: la píldora «" + codigo + "» ya está en " + otra);
            }
        }

        // Las tarjetas y lo que usan.
        List<TarjetaMarcada> marcadas = LectorTarjetas.leer(rel, cuerpo, nivel == null ? 0 : nivel, problemas);
        List<TarjetaLeida> tarjetas = new ArrayList<>();
        Set<String> usados = new LinkedHashSet<>();
        for (TarjetaMarcada t : marcadas) {
            String svg = null;
            String animado = null;
            if (t.visual() != null) {
                svg = recurso(t.visual(), rel, relDir, recursos, t.numero(), true);
                usados.add(relDir + "/" + t.visual());
            }
            if (t.animacion() != null) {
                animado = recurso(t.animacion(), rel, relDir, recursos, t.numero(), false);
                usados.add(relDir + "/" + t.animacion());
            }
            tarjetas.add(new TarjetaLeida(t.tipo(), t.texto(), svg, animado));
        }

        boolean sinErrores = hayErrores(rel) == 0 && usados.stream().allMatch(u -> hayErrores(u) == 0);
        // Un borrador con algún problema no entra: podrían faltarle campos.
        if (sinErrores && estado != null && marcadas.size() == tarjetas.size()) {
            boolean aplicarHoy = marcadas.stream().filter(t -> t.tipo() == TipoTarjeta.FINAL)
                    .anyMatch(t -> APLICAR_HOY.matcher(t.texto()).find());
            pildoras.add(new PildoraLeida(rel, codigo, version, estado, rutaCodigo, ramaCodigo, orden, nivel, tipo,
                    hilo, titulo, gancho, minutos, licencia, estructura, visual, aplicarHoy, mito, hechoPor, juicio,
                    imagenUrl, List.copyOf(fuentesPildora), autores == null ? List.of() : List.copyOf(autores),
                    audio, List.copyOf(tarjetas), List.copyOf(retos)));
        }
        return nivel;
    }

    private AudioLeido leerAudio(Mapa m) {
        Mapa a = m.mapa("audio");
        if (a == null) {
            return null;
        }
        String tipo = a.opcion("tipo", true, VOCES);
        String url = a.https("url", 500);
        if (url == null && !a.hayError("url")) {
            a.error("url", "falta");
        } else if (url != null && !url.toLowerCase(Locale.ROOT).endsWith(".mp3")) {
            a.error("url", "tiene que acabar en .mp3");
        }
        Integer segundos = a.entero("segundos", true, 1, 1800);
        a.terminar();
        return tipo != null && url != null && segundos != null ? new AudioLeido(tipo, url, segundos) : null;
    }

    private List<RetoLeido> leerRetos(Mapa m, String rel) {
        List<RetoLeido> retos = new ArrayList<>();
        List<Object> lista = m.lista("retos", true);
        if (lista == null) {
            return retos;
        }
        if (lista.size() < 2 || lista.size() > 4) {
            m.error("retos", "hay " + lista.size() + "; van de 2 a 4");
        } else if (lista.size() != 3) {
            aviso(rel, "retos", "hay " + lista.size() + "; lo normal son 3");
        }
        int inmediatos = 0;
        for (int i = 0; i < lista.size(); i++) {
            String campo = "retos[" + i + "]";
            Mapa r = m.elemento(lista.get(i), campo);
            if (r == null) {
                continue;
            }
            String codigo = r.codigo("codigo", 100);
            Boolean inmediato = r.booleano("inmediato", true);
            String enunciado = r.texto("enunciado", true, 500);
            List<String> opciones = r.textos("opciones", true, 2, 4, 300);
            if (opciones != null && new HashSet<>(opciones).size() < opciones.size()) {
                r.error("opciones", "hay opciones repetidas");
            }
            Integer correcta = r.entero("correcta", true, 0, opciones == null ? SIN_TOPE : opciones.size() - 1);
            String explicacion = r.texto("explicacion", true, 1000);
            r.ignorar("variantes");
            r.terminar();
            if (Boolean.TRUE.equals(inmediato)) {
                inmediatos++;
            }
            if (codigo != null) {
                String otro = retosPorCodigo.putIfAbsent(codigo, rel + " (" + campo + ")");
                if (otro != null) {
                    firme(rel, campo + ".codigo", "código repetido: el reto «" + codigo + "» ya está en " + otro);
                }
            }
            if (codigo != null && inmediato != null && enunciado != null && opciones != null && correcta != null
                    && explicacion != null) {
                retos.add(new RetoLeido(codigo, inmediato, enunciado, List.copyOf(opciones), correcta, explicacion));
            }
        }
        if (inmediatos != 1 && !lista.isEmpty()) {
            m.error("retos", "tiene que haber exactamente uno con inmediato: true, y hay " + inmediatos);
        }
        return retos;
    }

    /** El contenido de un dibujo o una animación de la carpeta de la ruta; lo revisa una sola vez. */
    private String recurso(String nombre, String relPildora, String relDir, Map<String, Path> recursos, int tarjeta,
                           boolean esSvg) {
        String rel = relDir + "/" + nombre;
        Path ruta = recursos.get(nombre);
        if (ruta == null) {
            error(relPildora, "tarjeta " + tarjeta, (esSvg ? "el dibujo «" : "la animación «") + nombre
                    + "» no está en la carpeta de la ruta");
            return null;
        }
        usos.computeIfAbsent(rel, k -> new LinkedHashSet<>()).add(relPildora);
        if (revisados.add(rel)) {
            String texto = leerTexto(ruta, rel, esSvg ? MAX_SVG : MAX_JSON);
            contenidos.put(rel, texto);
            if (texto != null) {
                if (esSvg) {
                    ValidadorSvg.problemas(texto).forEach(p -> error(rel, null, p));
                } else {
                    ValidadorAnimacion.problemas(texto).forEach(p -> error(rel, null, p));
                    int fijos = ValidadorAnimacion.coloresFijos(texto);
                    if (fijos > 0) {
                        aviso(rel, null, fijos + (fijos == 1 ? " relleno o trazo no pide" : " rellenos o trazos no piden")
                                + " su color con nm texto, acento o exito: se queda fijo");
                    }
                }
            }
        }
        return contenidos.get(rel);
    }

    // ---------------------------------------------------- problemas y rebajas

    private void rebajarLosBorradores() {
        for (int i = 0; i < problemas.size(); i++) {
            Problema p = problemas.get(i);
            if (p.gravedad() == Gravedad.ERROR && !firmes.contains(p) && soloDeBorradores(p.fichero())) {
                problemas.set(i, new Problema(Gravedad.AVISO, p.fichero(), p.campo(), p.mensaje()));
            }
        }
    }

    private boolean soloDeBorradores(String fichero) {
        Set<String> quienes = usos.get(fichero);
        return borradores.contains(fichero) || (quienes != null && borradores.containsAll(quienes));
    }

    private long hayErrores(String fichero) {
        return problemas.stream().filter(p -> p.gravedad() == Gravedad.ERROR && p.fichero().equals(fichero)).count();
    }

    private void error(String fichero, String campo, String mensaje) {
        problemas.add(new Problema(Gravedad.ERROR, fichero, campo, mensaje));
    }

    private void aviso(String fichero, String campo, String mensaje) {
        problemas.add(new Problema(Gravedad.AVISO, fichero, campo, mensaje));
    }

    /** Un error que un borrador no rebaja. */
    private void firme(String fichero, String campo, String mensaje) {
        Problema p = new Problema(Gravedad.ERROR, fichero, campo, mensaje);
        problemas.add(p);
        firmes.add(p);
    }

    // ------------------------------------------------------------ ficheros

    /** Lo que hay en una carpeta, por orden alfabético y sin lo que empieza por punto. */
    private List<Path> listar(Path dir, String rel) {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> !p.getFileName().toString().startsWith("."))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            error(rel, null, "no se puede leer la carpeta: " + e);
            return List.of();
        }
    }

    /** Lee un fichero de texto: sin enlaces, con tope de peso mirado antes, UTF-8 estricto, sin BOM ni \r. */
    private String leerTexto(Path ruta, String rel, long maximo) {
        try {
            if (Files.isSymbolicLink(ruta)) {
                error(rel, null, "es un enlace simbólico: no se sigue");
                return null;
            }
            long peso = Files.size(ruta);
            if (peso > maximo) {
                error(rel, null, "pesa " + (peso / KB) + " KB; como mucho, " + (maximo / KB) + " KB");
                return null;
            }
            String texto = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(Files.readAllBytes(ruta))).toString();
            if (texto.startsWith("﻿")) {
                texto = texto.substring(1);
            }
            return texto.replace("\r\n", "\n");
        } catch (CharacterCodingException e) {
            error(rel, null, "no es UTF-8 válido");
        } catch (IOException e) {
            error(rel, null, "no se puede leer: " + e);
        }
        return null;
    }

    private Map<?, ?> cargarYaml(String rel, int desplazamiento) {
        String texto = leerTexto(carpeta.resolve(rel), rel, MAX_TEXTO);
        return texto == null ? null : parsearYaml(texto, rel, desplazamiento);
    }

    /** YAML seguro: sin tipos de Java y sin claves repetidas. Null, con su error, si no se puede leer. */
    private Map<?, ?> parsearYaml(String texto, String rel, int desplazamiento) {
        Object raiz;
        try {
            LoaderOptions opciones = new LoaderOptions();
            opciones.setAllowDuplicateKeys(false);
            Yaml yaml = new Yaml(new SafeConstructor(opciones), new Representer(new DumperOptions()),
                    new DumperOptions(), opciones, new Resolver());
            raiz = yaml.load(texto);
        } catch (MarkedYAMLException e) {
            Mark marca = e.getProblemMark() != null ? e.getProblemMark() : e.getContextMark();
            String donde = marca == null ? "" : " (línea " + (marca.getLine() + 1 + desplazamiento) + ")";
            String que = e.getProblem() != null ? e.getProblem() : e.getMessage();
            firme(rel, null, "YAML ilegible" + donde + ": " + que);
            return null;
        } catch (YAMLException | ClassCastException | IllegalArgumentException e) {
            firme(rel, null, "YAML ilegible: " + e.getMessage());
            return null;
        }
        if (!(raiz instanceof Map<?, ?> mapa)) {
            firme(rel, null, raiz == null ? "está vacío" : "tiene que ser una lista de campos «clave: valor»");
            return null;
        }
        return mapa;
    }

    // ---------------------------------------------------- campos con su tipo

    /** Un mapa YAML del que se sacan los campos con su tipo, apuntando cada fallo a su fichero y campo. */
    private final class Mapa {
        private final String fichero;
        private final String prefijo;
        private final Map<?, ?> datos;
        private final Set<Object> tomadas = new HashSet<>();
        private final Set<String> conError = new HashSet<>();

        Mapa(String fichero, String prefijo, Map<?, ?> datos) {
            this.fichero = fichero;
            this.prefijo = prefijo;
            this.datos = datos;
        }

        void error(String clave, String mensaje) {
            conError.add(clave);
            LecturaContenido.this.error(fichero, prefijo + clave, mensaje);
        }

        boolean hayError(String clave) {
            return conError.contains(clave);
        }

        void ignorar(String clave) {
            tomadas.add(clave);
        }

        /** Los campos que no están en las tablas son erratas. */
        void terminar() {
            for (Object clave : datos.keySet()) {
                if (!tomadas.contains(clave)) {
                    LecturaContenido.this.error(fichero, prefijo + clave, "campo desconocido: ¿es una errata?");
                }
            }
        }

        private Object tomar(String clave) {
            tomadas.add(clave);
            return datos.get(clave);
        }

        String texto(String clave, boolean obligatorio, int maximo) {
            Object v = tomar(clave);
            if (v == null) {
                if (obligatorio) {
                    error(clave, "falta");
                }
                return null;
            }
            if (!(v instanceof String s)) {
                error(clave, v instanceof Map || v instanceof List
                        ? "tiene que ser texto" : "tiene que ser texto: ponlo entre comillas");
                return null;
            }
            String limpio = s.strip();
            if (limpio.isEmpty()) {
                if (obligatorio) {
                    error(clave, "está vacío");
                }
                return null;
            }
            int largo = limpio.codePointCount(0, limpio.length());
            if (largo > maximo) {
                error(clave, "tiene " + largo + " caracteres; como mucho, " + maximo);
            }
            return limpio;
        }

        String codigo(String clave, int maximo) {
            String c = texto(clave, true, maximo);
            if (c != null && !CODIGO.matcher(c).matches()) {
                error(clave, "tiene que ser minúsculas sin tildes, cifras y guiones (a-z, 0-9, -), p. ej. «mi-codigo»");
            }
            return c;
        }

        String https(String clave, int maximo) {
            String u = texto(clave, false, maximo);
            if (u != null && !u.startsWith("https://")) {
                error(clave, "tiene que empezar por https://");
            }
            return u;
        }

        String opcion(String clave, boolean obligatorio, Set<String> validas) {
            String v = texto(clave, obligatorio, SIN_TOPE);
            if (v != null && !validas.contains(v)) {
                error(clave, "tiene que ser uno de: " + String.join(", ", new java.util.TreeSet<>(validas)));
                return null;
            }
            return v;
        }

        Integer entero(String clave, boolean obligatorio, int minimo, int maximo) {
            Object v = tomar(clave);
            if (v == null) {
                if (obligatorio) {
                    error(clave, "falta");
                }
                return null;
            }
            if (v instanceof String) {
                error(clave, "tiene que ser un número entero, sin comillas");
                return null;
            }
            if (!(v instanceof Integer || v instanceof Long || v instanceof BigInteger)) {
                error(clave, "tiene que ser un número entero");
                return null;
            }
            long n = v instanceof Integer i ? i : v instanceof Long l ? l : Long.MAX_VALUE;
            if (n < minimo || n > maximo) {
                error(clave, maximo == SIN_TOPE ? "tiene que ser " + minimo + " o más"
                        : "tiene que estar entre " + minimo + " y " + maximo);
                return null;
            }
            return (int) n;
        }

        Boolean booleano(String clave, boolean obligatorio) {
            Object v = tomar(clave);
            if (v == null) {
                if (obligatorio) {
                    error(clave, "falta");
                }
                return null;
            }
            if (!(v instanceof Boolean b)) {
                error(clave, "tiene que ser true o false");
                return null;
            }
            return b;
        }

        List<Object> lista(String clave, boolean obligatorio) {
            Object v = tomar(clave);
            if (v == null) {
                if (obligatorio) {
                    error(clave, "falta");
                }
                return null;
            }
            if (!(v instanceof List<?> l)) {
                error(clave, "tiene que ser una lista");
                return null;
            }
            return new ArrayList<>(l);
        }

        /** Una lista de textos con su número de elementos y el largo de cada uno. */
        List<String> textos(String clave, boolean obligatorio, int minimo, int maximo, int largoMaximo) {
            List<Object> lista = lista(clave, obligatorio);
            if (lista == null) {
                return null;
            }
            if (lista.size() < minimo || lista.size() > maximo) {
                error(clave, "hay " + lista.size() + "; " + (maximo == SIN_TOPE
                        ? "tiene que haber al menos " + minimo : "van de " + minimo + " a " + maximo));
            }
            List<String> salida = new ArrayList<>();
            for (int i = 0; i < lista.size(); i++) {
                Object v = lista.get(i);
                String campo = clave + "[" + i + "]";
                if (!(v instanceof String s) || s.isBlank()) {
                    error(campo, v instanceof String || v == null ? "está vacío"
                            : v instanceof Map || v instanceof List
                            ? "tiene que ser texto" : "tiene que ser texto: ponlo entre comillas");
                    continue;
                }
                String limpio = s.strip();
                int largo = limpio.codePointCount(0, limpio.length());
                if (largo > largoMaximo) {
                    error(campo, "tiene " + largo + " caracteres; como mucho, " + largoMaximo);
                }
                salida.add(limpio);
            }
            return salida;
        }

        Mapa mapa(String clave) {
            Object v = tomar(clave);
            return v == null ? null : elemento(v, clave);
        }

        /** Un elemento de una lista, o un campo, que tiene que ser a su vez un mapa de campos. */
        Mapa elemento(Object v, String campo) {
            if (!(v instanceof Map<?, ?> mapa)) {
                LecturaContenido.this.error(fichero, prefijo + campo, "tiene que ser un grupo de campos «clave: valor»");
                return null;
            }
            return new Mapa(fichero, prefijo + campo + ".", mapa);
        }
    }
}
