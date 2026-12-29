package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.TipoFuente;
import com.norday.conocimiento.model.TipoPildora;
import com.norday.conocimiento.model.TipoTarjeta;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Sin Spring ni base de datos: la carpeta de ejemplo se copia a un directorio temporal y se estropea a medida. */
class LectorContenidoTest {

    private static final Path EJEMPLO = Path.of("src", "test", "resources", "contenido-ejemplo");
    private static final String RUTA = "rutas/cocina/pan-de-cada-dia/";
    private static final String MD = RUTA + "01-pan-duro.md";
    private static final String MD2 = RUTA + "02-otra.md";
    private static final String HILOS = RUTA + "01-pan-duro-hilos.svg";
    private static final String JSON = RUTA + "01-pan-duro-sitios.json";

    private final LectorContenido lector = new LectorContenido();

    @TempDir
    Path tmp;
    private Path carpeta;

    @BeforeEach
    void copiarElEjemplo() throws IOException {
        carpeta = copiaDelEjemplo("contenido");
    }

    private Path copiaDelEjemplo(String nombre) throws IOException {
        Path raiz = tmp.resolve(nombre);
        try (Stream<Path> todo = Files.walk(EJEMPLO)) {
            for (Path origen : todo.toList()) {
                Path destino = raiz.resolve(EJEMPLO.relativize(origen).toString());
                if (Files.isDirectory(origen)) {
                    Files.createDirectories(destino);
                } else {
                    Files.copy(origen, destino);
                }
            }
        }
        return raiz;
    }

    // ------------------------------------------------------------- ayudas

    private String leerFichero(String rel) throws IOException {
        return Files.readString(carpeta.resolve(rel));
    }

    private void escribir(String rel, String texto) throws IOException {
        Files.createDirectories(carpeta.resolve(rel).getParent());
        Files.writeString(carpeta.resolve(rel), texto);
    }

    /** Falla si el texto a cambiar no está: si no, el test pasaría sin probar nada. */
    private static String sust(String texto, String de, String a) {
        assertTrue(texto.contains(de), "no está: " + de);
        return texto.replace(de, a);
    }

    private void cambiar(String rel, String de, String a) throws IOException {
        escribir(rel, sust(leerFichero(rel), de, a));
    }

    /** Todos los problemas, haya excepción o no. */
    private List<Problema> problemas() {
        try {
            return lector.leer(carpeta).avisos();
        } catch (ContenidoInvalidoException e) {
            return e.problemas();
        }
    }

    private static Problema buscar(List<Problema> todos, Gravedad gravedad, String fichero, String campo) {
        return todos.stream()
                .filter(p -> p.gravedad() == gravedad && p.fichero().equals(fichero)
                        && java.util.Objects.equals(p.campo(), campo))
                .findFirst()
                .orElseGet(() -> fail("no sale " + gravedad + " " + fichero + " · " + campo + "; sale:\n"
                        + todos.stream().map(Problema::toString).collect(java.util.stream.Collectors.joining("\n"))));
    }

    private static boolean hay(List<Problema> todos, Gravedad gravedad) {
        return todos.stream().anyMatch(p -> p.gravedad() == gravedad);
    }

    private static String reto(int i) {
        return "  - codigo: cocina-pan-duro-r" + i + "\n    inmediato: false\n    enunciado: Pregunta " + i
                + "\n    opciones:\n      - Una\n      - Otra\n    correcta: 1\n    explicacion: Porque sí.\n";
    }

    /** El mismo texto con los retos 2 a n cambiados por unos mínimos (n = 1: solo el primero). */
    private static String conRetos(String md, int n) {
        int desde = md.indexOf("  - codigo: cocina-pan-duro-r2\n");
        int hasta = md.indexOf("procedencia:\n");
        assertTrue(desde > 0 && hasta > desde);
        StringBuilder nuevos = new StringBuilder();
        for (int i = 2; i <= n; i++) {
            nuevos.append(reto(i));
        }
        return md.substring(0, desde) + nuevos + md.substring(hasta);
    }

    /** Una segunda píldora, copia de la primera con otros códigos. */
    private String segunda(UnaryOperator<String> cambio) throws IOException {
        String texto = cambio.apply(leerFichero(MD));
        texto = sust(texto, "codigo: cocina-pan-duro\n", "codigo: cocina-otra\n");
        return sust(texto, "cocina-pan-duro-r", "cocina-otra-r");
    }

    // ------------------------------------------------------------ el ejemplo

    @Test
    void elEjemploSeLeeEntero() {
        ContenidoLeido leido = lector.leer(carpeta);

        assertEquals(List.of(), leido.avisos());
        assertEquals(1, leido.ramas().size());
        assertEquals(new RamaLeida("cocina", "Cocina", "Lo que pasa dentro de la olla y por qué.", "#E07A5F", "🍳", 1),
                leido.ramas().get(0));
        assertEquals(List.of("almidon-y-frio", "panaderia-tranquila"),
                leido.fuentes().stream().map(FuenteLeida::codigo).toList());
        assertEquals(TipoFuente.PAPER, leido.fuentes().get(0).tipo());
        assertNull(leido.fuentes().get(0).url());
        assertEquals(2019, leido.fuentes().get(1).anio());
        assertEquals(List.of(new RutaLeida("pan-de-cada-dia", "cocina", "El pan de cada día",
                "De la masa a la tostada, sin misterios.", 1)), leido.rutas());
        assertEquals(1, leido.pildoras().size());

        PildoraLeida p = leido.pildoras().get(0);
        assertEquals(MD, p.fichero());
        assertEquals("cocina-pan-duro", p.codigo());
        assertEquals(EstadoContenido.APROBADA, p.estado());
        assertEquals("pan-de-cada-dia", p.rutaCodigo());
        assertEquals("cocina", p.ramaCodigo());
        assertEquals(1, p.orden());
        assertEquals(1, p.nivel());
        assertEquals(TipoPildora.CONCEPTO, p.tipo());
        assertNull(p.hilo());
        assertEquals("mito-refutacion", p.estructura());
        assertEquals("comparacion", p.visual());
        assertEquals("El pan se pone duro porque pierde agua.", p.mito());
        assertEquals("claude-chat", p.hechoPor());
        assertNull(p.juicio());
        assertNull(p.imagenUrl());
        assertTrue(p.aplicarHoy());
        assertEquals(List.of("panaderia-tranquila", "almidon-y-frio"), p.fuentes());
        assertEquals(List.of("Carla Levadura"), p.autores());
        assertNull(p.audio());

        assertEquals(List.of(TipoTarjeta.NORI_APERTURA, TipoTarjeta.PREGUNTA, TipoTarjeta.CONTENIDO,
                        TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO,
                        TipoTarjeta.FINAL, TipoTarjeta.NORI_CIERRE),
                p.tarjetas().stream().map(TarjetaLeida::tipo).toList());
        List<TarjetaLeida> t = p.tarjetas();
        assertTrue(t.get(0).visualSvg().startsWith("<svg"));
        assertNull(t.get(0).visualAnimado());
        assertNull(t.get(2).visualSvg());
        assertTrue(t.get(3).visualSvg().contains("Recién hecho"));
        assertNull(t.get(3).visualAnimado());
        assertTrue(t.get(4).visualSvg().contains("Congelador"));
        assertTrue(t.get(4).visualAnimado().startsWith("{\"v\": \"5.7.0\""));
        assertTrue(t.get(3).texto().startsWith("### Bruno Harina\n## El almidón se ordena\n"));

        assertEquals(3, p.retos().size());
        assertEquals(List.of(true, false, false), p.retos().stream().map(RetoLeido::inmediato).toList());
        assertEquals(List.of(1, 0, 1), p.retos().stream().map(RetoLeido::correcta).toList());
        assertEquals("Porque su almidón se vuelve a ordenar al enfriarse", p.retos().get(0).opciones().get(1));
    }

    @Test
    void elBloqueAudioSeLeeConSusTresValores() throws IOException {
        cambiar(MD, "version: 1\n", "version: 1\naudio:\n  tipo: voz-quim\n  url: https://example.com/a.mp3\n  segundos: 95\n");
        PildoraLeida p = lector.leer(carpeta).pildoras().get(0);
        assertEquals(new AudioLeido("voz-quim", "https://example.com/a.mp3", 95), p.audio());
    }

    // ------------------------------------------------- un caso por cada error

    private static Arguments caso(String nombre, String fichero, UnaryOperator<String> cambio, String campo) {
        return Arguments.of(nombre, fichero, cambio, campo);
    }

    private static UnaryOperator<String> sustituye(String de, String a) {
        return texto -> sust(texto, de, a);
    }

    static Stream<Arguments> errores() {
        return Stream.of(
                caso("codigo con mayúsculas", MD, sustituye("codigo: cocina-pan-duro\n", "codigo: Cocina-Pan\n"), "codigo"),
                caso("clave desconocida", MD, sustituye("version: 1\n", "version: 1\ngacho: x\n"), "gacho"),
                caso("clave repetida", MD, sustituye("version: 1\n", "version: 1\nversion: 2\n"), null),
                caso("nivel 4", MD, sustituye("nivel: 1\n", "nivel: 4\n"), "nivel"),
                caso("version entre comillas", MD, sustituye("version: 1\n", "version: \"1\"\n"), "version"),
                caso("version con decimales", MD, sustituye("version: 1\n", "version: 2.0\n"), "version"),
                caso("titulo numérico", MD, sustituye("titulo: El pan no se pone duro por secarse", "titulo: 1984"), "titulo"),
                caso("falta gancho", MD, sustituye("gancho: Guardas el pan bien cerrado y mañana está duro igual. ¿Quién ha sido?\n", ""), "gancho"),
                caso("titulo de 201", MD, sustituye("titulo: El pan no se pone duro por secarse", "titulo: " + "a".repeat(201)), "titulo"),
                caso("estado desconocido", MD, sustituye("estado: aprobada", "estado: publicada"), "estado"),
                caso("minutos 11", MD, sustituye("minutos: 2\n", "minutos: 11\n"), "minutos"),
                caso("sin [final]", MD, sustituye("[final]\n", "[contenido]\n"), "tarjetas"),
                caso("un solo reto", MD, texto -> conRetos(texto, 1), "retos"),
                caso("cinco retos", MD, texto -> conRetos(texto, 5), "retos"),
                caso("ningún inmediato", MD, sustituye("inmediato: true", "inmediato: false"), "retos"),
                caso("dos inmediatos", MD, sustituye("inmediato: false", "inmediato: true"), "retos"),
                caso("correcta fuera de rango", MD, sustituye("correcta: 0\n", "correcta: 3\n"), "retos[1].correcta"),
                caso("opciones repetidas", MD, sustituye("      - En la nevera\n", "      - En la nevera\n      - En la nevera\n"), "retos[1].opciones"),
                caso("hilo sin hilo", MD, sustituye("tipo: concepto", "tipo: hilo"), "hilo"),
                caso("concepto con hilo", MD, sustituye("tipo: concepto", "tipo: concepto\nhilo: capitulo 3"), "hilo"),
                caso("fuente inexistente", MD, sustituye("  - almidon-y-frio\n", "  - no-existe\n"), "fuentes[1]"),
                caso("fuente repetida", MD, sustituye("  - almidon-y-frio\n", "  - panaderia-tranquila\n"), "fuentes[1]"),
                caso("url con http", MD, sustituye("version: 1\n", "version: 1\nimagen_url: http://example.com/a.png\n"), "imagen_url"),
                caso("visual desconocido", MD, sustituye("visual: comparacion", "visual: dibujito"), "visual"),
                caso("audio incompleto", MD, sustituye("version: 1\n", "version: 1\naudio:\n  tipo: voz-ia\n  segundos: 5\n"), "audio.url"),
                caso("dibujo que no está", MD, sustituye("visual=01-pan-duro-hilos.svg", "visual=01-pan-duro-nada.svg"), "tarjeta 4"),
                caso("animación que no está", MD, sustituye("animacion=01-pan-duro-sitios.json", "animacion=01-pan-duro-nada.json"), "tarjeta 5"),
                caso("dibujo con script", HILOS, sustituye("</svg>", "<script>x()</script></svg>"), null),
                caso("animación con capa de texto", JSON, sustituye("\"ty\":4,\"ind\":1", "\"ty\":5,\"ind\":1"), null),
                caso("ruta con orden 0", RUTA + "ruta.yaml", sustituye("orden: 1", "orden: 0"), "orden"),
                caso("ruta con otro código", RUTA + "ruta.yaml", sustituye("codigo: pan-de-cada-dia", "codigo: pan"), "codigo"),
                caso("rama con color sin almohadilla", "ramas.yaml", sustituye("\"#E07A5F\"", "\"E07A5F\""), "ramas[0].color"),
                caso("fuente con otro código", "fuentes/almidon-y-frio.yaml", sustituye("codigo: almidon-y-frio", "codigo: otra"), "codigo"),
                caso("fuente de tipo desconocido", "fuentes/almidon-y-frio.yaml", sustituye("tipo: paper", "tipo: blog"), "tipo"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("errores")
    void cadaErrorDiceFicheroYCampo(String nombre, String fichero, UnaryOperator<String> cambio, String campo)
            throws IOException {
        escribir(fichero, cambio.apply(leerFichero(fichero)));

        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class, () -> lector.leer(carpeta));
        buscar(e.problemas(), Gravedad.ERROR, fichero, campo);
    }

    @Test
    void elMensajeDeUnErrorDiceQueEs() throws IOException {
        cambiar(MD, "correcta: 0\n", "correcta: 3\n");
        Problema p = buscar(problemas(), Gravedad.ERROR, MD, "retos[1].correcta");
        assertEquals("ERROR " + MD + " · retos[1].correcta · tiene que estar entre 0 y 2", p.toString());
    }

    @Test
    void asiLosVeQuienPublica() throws IOException {
        cambiar(MD, "version: 1\n", "version: 1\ngacho: x\n");
        cambiar(MD, "titulo: El pan no se pone duro por secarse", "titulo: 1984");
        cambiar(HILOS, "</svg>", "<script>x()</script></svg>");
        List<String> lineas = problemas().stream().map(Problema::toString).toList();
        assertEquals(List.of(
                "ERROR " + MD + " · titulo · tiene que ser texto: ponlo entre comillas",
                "ERROR " + MD + " · gacho · campo desconocido: ¿es una errata?",
                "ERROR " + HILOS + " · no puede llevar <script>"), lineas);
    }

    @Test
    void unNumeroDondeVaTextoExplicaQueHayQuePonerComillas() throws IOException {
        cambiar(MD, "titulo: El pan no se pone duro por secarse", "titulo: 1984");
        assertEquals("tiene que ser texto: ponlo entre comillas", buscar(problemas(), Gravedad.ERROR, MD, "titulo").mensaje());
    }

    @Test
    void laClaveRepetidaDiceLaLineaDelFichero() throws IOException {
        // «version: 1» está en la línea 3 del fichero; la repetida, en la 4.
        cambiar(MD, "version: 1\n", "version: 1\nversion: 2\n");
        Problema p = buscar(problemas(), Gravedad.ERROR, MD, null);
        assertTrue(p.mensaje().contains("YAML ilegible (línea 4)"), p.toString());
    }

    @Test
    void elRetoRepetidoEnOtraPildoraSeDiceEnLaSegunda() throws IOException {
        escribir(MD2, sust(leerFichero(MD), "codigo: cocina-pan-duro\n", "codigo: cocina-otra\n"));
        List<Problema> todos = problemas();
        Problema p = buscar(todos, Gravedad.ERROR, MD2, "retos[0].codigo");
        assertTrue(p.mensaje().contains(MD), p.toString());
        buscar(todos, Gravedad.ERROR, MD2, "retos[2].codigo");
    }

    @Test
    void laPildoraRepetidaDiceLosDosFicheros() throws IOException {
        escribir(MD2, sust(leerFichero(MD), "cocina-pan-duro-r", "cocina-otra-r"));
        Problema p = buscar(problemas(), Gravedad.ERROR, MD2, "codigo");
        assertTrue(p.mensaje().contains(MD), p.toString());
    }

    @Test
    void dosPildorasConElMismoNumeroDiceCual() throws IOException {
        escribir(RUTA + "01-otra.md", segunda(t -> t));
        Problema p = buscar(problemas(), Gravedad.ERROR, RUTA + "01-pan-duro.md", null);
        assertTrue(p.mensaje().contains("01-otra.md"), p.toString());
    }

    // --------------------------------------------------- lo abierto no falla

    @Test
    void loAbiertoNoFalla() throws IOException {
        for (int retos : new int[]{2, 4}) {
            carpeta = copiaDelEjemplo("abierta" + retos);
            String md = leerFichero(MD);
            int finCabecera = md.indexOf("---\n", 4) + 4;
            String cabecera = sust(conRetos(md.substring(0, finCabecera), retos), "visual: comparacion\n", "");
            escribir(MD, cabecera + "[contenido]\n## Uno\n\nTexto uno.\n+++\n[contenido]\n## Dos\n\nTexto dos.\n+++\n"
                    + "[contenido]\n## Tres\n\nTexto tres.\n+++\n[final]\nLa idea.\n");

            ContenidoLeido leido = lector.leer(carpeta);

            PildoraLeida p = leido.pildoras().get(0);
            assertEquals(4, p.tarjetas().size());
            assertEquals(retos, p.retos().size());
            assertNull(p.visual());
            assertFalse(p.aplicarHoy());
            buscar(leido.avisos(), Gravedad.AVISO, MD, "tarjetas");
            buscar(leido.avisos(), Gravedad.AVISO, MD, "retos");
            // Los dibujos que ya no usa nadie, también avisan.
            buscar(leido.avisos(), Gravedad.AVISO, HILOS, null);
        }
    }

    @Test
    void unGanchoLargoSoloAvisa() throws IOException {
        cambiar(MD, "gancho: Guardas el pan bien cerrado y mañana está duro igual. ¿Quién ha sido?",
                "gancho: " + "palabra ".repeat(16).strip());
        buscar(lector.leer(carpeta).avisos(), Gravedad.AVISO, MD, "gancho");
    }

    @Test
    void unNivelQueBajaAvisa() throws IOException {
        escribir(RUTA + "02-otra.md", segunda(t -> sust(t, "nivel: 1\n", "nivel: 2\n")));
        cambiar(MD, "nivel: 1\n", "nivel: 3\n");
        List<Problema> todos = problemas();
        assertFalse(hay(todos, Gravedad.ERROR), todos.toString());
        buscar(todos, Gravedad.AVISO, MD2, "nivel");
    }

    @Test
    void unaRutaSinPildorasAvisa() throws IOException {
        escribir(RUTA.replace("pan-de-cada-dia", "vacia") + "ruta.yaml", "codigo: vacia\ntitulo: Vacía\norden: 2\n");
        buscar(problemas(), Gravedad.AVISO, "rutas/cocina/vacia/ruta.yaml", null);
    }

    @Test
    void unFicheroDeOtroTipoEnLaRutaAvisaYUnoOcultoNo() throws IOException {
        escribir(RUTA + "notas.txt", "hola");
        escribir(RUTA + ".oculto", "hola");
        List<Problema> todos = problemas();
        buscar(todos, Gravedad.AVISO, RUTA + "notas.txt", null);
        assertTrue(todos.stream().noneMatch(p -> p.fichero().contains(".oculto")), todos.toString());
        assertFalse(hay(todos, Gravedad.ERROR));
    }

    @Test
    void unColorFijoEnLaAnimacionAvisa() throws IOException {
        cambiar(JSON, "\"nm\":\"exito\"", "\"nm\":\"verde\"");
        buscar(lector.leer(carpeta).avisos(), Gravedad.AVISO, JSON, null);
    }

    // ------------------------------------------------------- todos a la vez

    @Test
    void dosErroresEnDosFicherosSalenEnLaMismaExcepcion() throws IOException {
        cambiar(MD, "nivel: 1\n", "nivel: 4\n");
        cambiar(RUTA + "ruta.yaml", "orden: 1", "orden: 0");

        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class, () -> lector.leer(carpeta));

        buscar(e.problemas(), Gravedad.ERROR, MD, "nivel");
        buscar(e.problemas(), Gravedad.ERROR, RUTA + "ruta.yaml", "orden");
        assertTrue(e.getMessage().contains("ERROR " + MD + " · nivel"), e.getMessage());
        assertTrue(e.getMessage().contains("ERROR " + RUTA + "ruta.yaml · orden"), e.getMessage());
    }

    @Test
    void elMensajeListaLosErroresAntesQueLosAvisos() throws IOException {
        escribir(RUTA + "notas.txt", "hola");
        cambiar(MD, "nivel: 1\n", "nivel: 4\n");
        List<String> lineas = List.of(assertThrows(ContenidoInvalidoException.class, () -> lector.leer(carpeta))
                .getMessage().split("\n"));
        assertTrue(lineas.get(0).startsWith("ERROR "), lineas.toString());
        assertTrue(lineas.get(lineas.size() - 1).startsWith("AVISO "), lineas.toString());
    }

    // --------------------------------------------------------------- seguro

    @Test
    void unTipoDeJavaEnElYamlEsUnError() throws IOException {
        cambiar(MD, "version: 1\n", "version: !!javax.script.ScriptEngineManager []\n");
        Problema p = buscar(problemas(), Gravedad.ERROR, MD, null);
        assertTrue(p.mensaje().startsWith("YAML ilegible"), p.toString());
    }

    @Test
    void unEnlaceSimbolicoEsUnError() throws IOException {
        Path destino = carpeta.resolve(RUTA + "01-pan-duro-hilos.svg");
        Path enlace = carpeta.resolve(RUTA + "01-pan-duro-enlace.svg");
        try {
            Files.createSymbolicLink(enlace, destino.getFileName());
        } catch (UnsupportedOperationException | IOException e) {
            Assumptions.abort("el sistema de ficheros no admite enlaces");
        }
        cambiar(MD, "visual=01-pan-duro-hilos.svg", "visual=01-pan-duro-enlace.svg");
        buscar(problemas(), Gravedad.ERROR, RUTA + "01-pan-duro-enlace.svg", null);
    }

    @Test
    void unByteQueNoEsUtf8EsUnError() throws IOException {
        byte[] original = Files.readAllBytes(carpeta.resolve(MD));
        byte[] roto = new byte[original.length + 1];
        System.arraycopy(original, 0, roto, 0, original.length);
        roto[original.length] = (byte) 0xFF;
        Files.write(carpeta.resolve(MD), roto);
        assertTrue(buscar(problemas(), Gravedad.ERROR, MD, null).mensaje().contains("UTF-8"));
    }

    // ---------------------------------------------------------- borradores

    @Test
    void unBorradorConProblemasSoloAvisaYNoSeCarga() throws IOException {
        // Un reto y un dibujo que no está.
        escribir(MD2, segunda(t -> sust(sust(conRetos(t, 1), "estado: aprobada", "estado: borrador"),
                "visual=01-pan-duro-hilos.svg", "visual=02-no-esta.svg")));

        ContenidoLeido leido = lector.leer(carpeta);

        buscar(leido.avisos(), Gravedad.AVISO, MD2, "retos");
        buscar(leido.avisos(), Gravedad.AVISO, MD2, "tarjeta 4");
        assertEquals(List.of("cocina-pan-duro"), leido.pildoras().stream().map(PildoraLeida::codigo).toList());
        assertEquals(1, leido.rutas().size());
    }

    @Test
    void unBorradorCorrectoSiSeLee() throws IOException {
        escribir(MD2, segunda(t -> sust(t, "estado: aprobada", "estado: borrador")));

        ContenidoLeido leido = lector.leer(carpeta);

        assertEquals(List.of(), leido.avisos());
        assertEquals(List.of("cocina-pan-duro", "cocina-otra"), leido.pildoras().stream().map(PildoraLeida::codigo).toList());
        assertEquals(EstadoContenido.BORRADOR, leido.pildoras().get(1).estado());
    }

    @Test
    void losCodigosEnBorradorIncluyenElBuenoYElQueTieneProblemas() throws IOException {
        escribir(MD2, segunda(t -> sust(t, "estado: aprobada", "estado: borrador")));
        // Un tercero a medias (un solo reto): no entra en pildoras, pero su código sí en codigosEnBorrador.
        escribir(RUTA + "03-tercera.md", sust(sust(sust(conRetos(leerFichero(MD), 1), "estado: aprobada", "estado: borrador"),
                "codigo: cocina-pan-duro\n", "codigo: cocina-tercera\n"), "cocina-pan-duro-r", "cocina-tercera-r"));

        ContenidoLeido leido = lector.leer(carpeta);

        assertEquals(java.util.Set.of("cocina-otra", "cocina-tercera"), leido.codigosEnBorrador());
        assertEquals(List.of("cocina-pan-duro", "cocina-otra"),
                leido.pildoras().stream().map(PildoraLeida::codigo).toList());
    }

    @Test
    void unBorradorSinCodigoValidoEsUnErrorQueNoSeRebaja() throws IOException {
        String borrador = sust(sust(leerFichero(MD), "estado: aprobada", "estado: borrador"),
                "cocina-pan-duro-r", "cocina-otra-r");
        escribir(MD2, sust(borrador, "codigo: cocina-pan-duro\n", "codigo: Código Malo\n"));
        List<Problema> malo = problemas();
        assertTrue(malo.stream().anyMatch(q -> q.gravedad() == Gravedad.ERROR && q.fichero().equals(MD2)
                && "codigo".equals(q.campo()) && q.mensaje().contains("borrador")), malo.toString());

        escribir(MD2, sust(borrador, "codigo: cocina-pan-duro\n", ""));
        List<Problema> todos = problemas();
        assertTrue(todos.stream().anyMatch(q -> q.gravedad() == Gravedad.ERROR && q.fichero().equals(MD2)
                && "codigo".equals(q.campo()) && q.mensaje().contains("borrador")), todos.toString());
    }

    @Test
    void unBorradorConElCodigoRepetidoSigueFallando() throws IOException {
        escribir(MD2, sust(sust(leerFichero(MD), "cocina-pan-duro-r", "cocina-otra-r"), "estado: aprobada",
                "estado: borrador"));
        buscar(problemas(), Gravedad.ERROR, MD2, "codigo");
    }

    @Test
    void unBorradorConElYamlIlegibleSigueFallando() throws IOException {
        escribir(MD2, segunda(t -> sust(sust(t, "estado: aprobada", "estado: borrador"), "version: 1\n", "version: [\n")));
        buscar(problemas(), Gravedad.ERROR, MD2, null);
    }

    @Test
    void elDibujoDeUnBorradorQueUsaUnaAprobadaSigueFallando() throws IOException {
        escribir(MD2, segunda(t -> sust(t, "estado: aprobada", "estado: borrador")));
        cambiar(HILOS, "</svg>", "<script>x()</script></svg>");
        buscar(problemas(), Gravedad.ERROR, HILOS, null);
    }

    @Test
    void elDibujoSoloDeUnBorradorSoloAvisa() throws IOException {
        escribir(MD2, segunda(t -> sust(sust(t, "estado: aprobada", "estado: borrador"),
                "visual=01-pan-duro-hilos.svg", "visual=02-roto.svg")));
        escribir(RUTA + "02-roto.svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1 1\"><script/></svg>");

        // Solo lo usa un borrador, y la aprobada está bien.
        List<Problema> todos = problemas();
        assertFalse(hay(todos, Gravedad.ERROR), todos.toString());
        buscar(todos, Gravedad.AVISO, RUTA + "02-roto.svg", null);
    }

    @Test
    void sinNingunaAprobadaEsUnError() throws IOException {
        cambiar(MD, "estado: aprobada", "estado: borrador");
        Problema p = buscar(problemas(), Gravedad.ERROR, ".", null);
        assertTrue(p.mensaje().contains("ninguna píldora aprobada"), p.toString());
    }

    // ------------------------------------------------- estructura y entorno

    @Test
    void unaRamaQueNoEstaEnRamasYaml() throws IOException {
        Files.move(carpeta.resolve("rutas/cocina"), carpeta.resolve("rutas/otra"));
        buscar(problemas(), Gravedad.ERROR, "rutas/otra", null);
    }

    @Test
    void unaRutaSinRutaYaml() throws IOException {
        Files.delete(carpeta.resolve(RUTA + "ruta.yaml"));
        buscar(problemas(), Gravedad.ERROR, "rutas/cocina/pan-de-cada-dia", null);
    }

    @Test
    void unMdQueNoSeLlamaNNnombre() throws IOException {
        escribir(RUTA + "pan.md", "hola");
        buscar(problemas(), Gravedad.ERROR, RUTA + "pan.md", null);
    }

    @Test
    void unDibujoConMayusculasEnElNombre() throws IOException {
        escribir(RUTA + "Dibujo.svg", "<svg/>");
        buscar(problemas(), Gravedad.ERROR, RUTA + "Dibujo.svg", null);
    }

    @Test
    void unFicheroQueNoEsYamlEnFuentes() throws IOException {
        escribir("fuentes/notas.txt", "hola");
        buscar(problemas(), Gravedad.ERROR, "fuentes/notas.txt", null);
    }

    @Test
    void sinRamasYamlSeDice() throws IOException {
        Files.delete(carpeta.resolve("ramas.yaml"));
        buscar(problemas(), Gravedad.ERROR, "ramas.yaml", null);
    }

    @Test
    void dosRamasConElMismoOrden() throws IOException {
        cambiar("ramas.yaml", "    orden: 1\n", "    orden: 1\n  - codigo: otra\n    nombre: Otra\n    orden: 1\n");
        buscar(problemas(), Gravedad.ERROR, "ramas.yaml", "ramas[1].orden");
    }

    @Test
    void dosRutasConElMismoCodigoEnDosRamas() throws IOException {
        cambiar("ramas.yaml", "    orden: 1\n", "    orden: 1\n  - codigo: otra\n    nombre: Otra\n    orden: 2\n");
        escribir("rutas/otra/pan-de-cada-dia/ruta.yaml", "codigo: pan-de-cada-dia\ntitulo: Otra vez\norden: 1\n");
        Problema p = buscar(problemas(), Gravedad.ERROR, "rutas/otra/pan-de-cada-dia/ruta.yaml", "codigo");
        assertTrue(p.mensaje().contains(RUTA + "ruta.yaml"), p.toString());
    }

    @Test
    void unaCarpetaVaciaYUnaQueNoExisteDanErrorConSuMensaje() throws IOException {
        Path vacia = Files.createDirectory(tmp.resolve("vacia"));
        List<Problema> deLaVacia = assertThrows(ContenidoInvalidoException.class, () -> lector.leer(vacia)).problemas();
        buscar(deLaVacia, Gravedad.ERROR, "ramas.yaml", null);
        buscar(deLaVacia, Gravedad.ERROR, ".", null);

        Problema p = assertThrows(ContenidoInvalidoException.class, () -> lector.leer(tmp.resolve("no-existe")))
                .problemas().get(0);
        assertTrue(p.mensaje().contains("no existe"), p.toString());
    }

    @Test
    void conBomYFinalesDeWindowsSale_lo_mismo() throws IOException {
        ContenidoLeido original = lector.leer(carpeta);
        for (String rel : List.of(MD, "ramas.yaml", RUTA + "ruta.yaml", "fuentes/almidon-y-frio.yaml",
                RUTA + "01-pan-duro-hilos.svg", JSON)) {
            String texto = leerFichero(rel).replace("\n", "\r\n");
            Files.write(carpeta.resolve(rel), ("﻿" + texto).getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(original, lector.leer(carpeta));
    }

    @Test
    void unSvgDe65KbYUnJsonDe257KbFallanPorElPeso() throws IOException {
        cambiar(HILOS, "</svg>", "<!--" + "a".repeat(65 * 1024) + "--></svg>");
        cambiar(JSON, "\"assets\": []", "\"assets\": [], \"relleno\": \"" + "a".repeat(257 * 1024) + "\"");
        List<Problema> todos = problemas();
        assertTrue(buscar(todos, Gravedad.ERROR, HILOS, null).mensaje().contains("pesa"));
        assertTrue(buscar(todos, Gravedad.ERROR, JSON, null).mensaje().contains("pesa"));
    }

    @Test
    void unSvgQueNadieUsaAvisa() throws IOException {
        escribir(RUTA + "01-pan-duro-sobra.svg", leerFichero(HILOS));
        List<Problema> todos = problemas();
        buscar(todos, Gravedad.AVISO, RUTA + "01-pan-duro-sobra.svg", null);
        assertFalse(hay(todos, Gravedad.ERROR));
    }

    @Test
    void leerDosVecesDaLoMismo() {
        assertEquals(lector.leer(carpeta), lector.leer(carpeta));
    }
}
