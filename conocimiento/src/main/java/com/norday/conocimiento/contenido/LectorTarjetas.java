package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.TipoTarjeta;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parte el cuerpo de una píldora (lo de debajo de la cabecera, con los finales
 * de línea ya en \n) en tarjetas y comprueba sus reglas. No abre ficheros: el
 * dibujo y la animación salen como nombres y los busca quien lo llama.
 *
 * Las píldoras son abiertas: lo que es solo recomendable avisa, no falla.
 */
final class LectorTarjetas {

    /** Una tarjeta, con su posición en el fichero (desde 1) y los nombres de su dibujo y su animación (null si no lleva). */
    record TarjetaMarcada(int numero, TipoTarjeta tipo, String texto, String visual, String animacion) {}

    static final int MAX_CONTENIDO = 12;
    static final int MAX_ANTETITULO = 40;
    static final int MAX_TITULAR = 70;
    static final int MAX_PREGUNTA = 200;
    static final int MAX_OPCION = 120;
    static final int PALABRAS_POR_TARJETA = 90;

    private static final Map<String, TipoTarjeta> TIPOS = Map.of(
            "nori-apertura", TipoTarjeta.NORI_APERTURA,
            "pregunta", TipoTarjeta.PREGUNTA,
            "contenido", TipoTarjeta.CONTENIDO,
            "final", TipoTarjeta.FINAL,
            "nori-cierre", TipoTarjeta.NORI_CIERRE);
    private static final Pattern SEPARADOR = Pattern.compile("(?m)^\\+\\+\\+[ \\t]*$");
    private static final Pattern MARCA = Pattern.compile("\\[([a-z-]+)((?: +[a-z]+=[^\\s\\]]+)*) *]");
    private static final Pattern FICHERO_SVG = Pattern.compile("[a-z0-9-]+\\.svg");
    private static final Pattern FICHERO_JSON = Pattern.compile("[a-z0-9-]+\\.json");
    private static final Pattern PROHIBIDO = Pattern.compile("(?m)^\\s*#|!\\[|]\\(|<[A-Za-z/!]");
    private static final Pattern PALABRA = Pattern.compile("[\\p{L}\\p{N}]+");
    /** Lo recomendado por nivel: mínimo y máximo de tarjetas de contenido y tope de palabras. */
    private static final int[][] RECOMENDADO = {{5, 5, 400}, {6, 6, 550}, {7, 8, 750}};

    private final String fichero;
    private final List<Problema> problemas;

    private LectorTarjetas(String fichero, List<Problema> problemas) {
        this.fichero = fichero;
        this.problemas = problemas;
    }

    /** @param nivel el de la cabecera; con uno que no sea 1, 2 o 3 no se avisa de las cantidades. */
    static List<TarjetaMarcada> leer(String fichero, String cuerpo, int nivel, List<Problema> problemas) {
        return new LectorTarjetas(fichero, problemas).leer(cuerpo, nivel);
    }

    private List<TarjetaMarcada> leer(String cuerpo, int nivel) {
        List<TarjetaMarcada> tarjetas = new ArrayList<>();
        String[] bloques = SEPARADOR.split(cuerpo, -1);
        boolean todas = true;
        for (int i = 0; i < bloques.length; i++) {
            TarjetaMarcada tarjeta = tarjeta(i + 1, bloques[i].strip());
            if (tarjeta == null) {
                todas = false;
            } else {
                tarjetas.add(tarjeta);
            }
        }
        // Con una marca ilegible, el orden y las cuentas darían errores que no lo son.
        if (todas) {
            comprobarOrden(tarjetas);
            avisarDeLasCantidades(tarjetas, nivel);
        }
        return tarjetas;
    }

    private TarjetaMarcada tarjeta(int numero, String bloque) {
        String campo = "tarjeta " + numero;
        int salto = bloque.indexOf('\n');
        String primera = (salto < 0 ? bloque : bloque.substring(0, salto)).strip();
        String texto = salto < 0 ? "" : bloque.substring(salto + 1).strip();
        Matcher marca = MARCA.matcher(primera);
        TipoTarjeta tipo = marca.matches() ? TIPOS.get(marca.group(1)) : null;
        if (tipo == null) {
            error(campo, "la primera línea tiene que decir su tipo, p. ej. [contenido], y dice «"
                    + primera.substring(0, Math.min(40, primera.length())) + "»");
            return null;
        }
        String visual = null;
        String animacion = null;
        Set<String> vistos = new HashSet<>();
        for (String atributo : marca.group(2).strip().split(" +")) {
            if (atributo.isEmpty()) {
                continue;
            }
            String nombre = atributo.substring(0, atributo.indexOf('='));
            String valor = atributo.substring(atributo.indexOf('=') + 1);
            if (!vistos.add(nombre)) {
                error(campo, "«" + nombre + "» está dos veces");
            } else if (nombre.equals("visual") && FICHERO_SVG.matcher(valor).matches()) {
                visual = valor;
            } else if (nombre.equals("animacion") && FICHERO_JSON.matcher(valor).matches()) {
                animacion = valor;
            } else {
                error(campo, "no vale «" + atributo + "»: solo visual=nombre.svg y animacion=nombre.json, "
                        + "de la misma carpeta");
            }
        }
        if (!vistos.isEmpty() && tipo != TipoTarjeta.NORI_APERTURA && tipo != TipoTarjeta.CONTENIDO) {
            error(campo, "solo la apertura y las de contenido llevan dibujo o animación");
        }
        if (vistos.contains("animacion") && !vistos.contains("visual")) {
            error(campo, "la animación necesita también su dibujo (visual=…): es lo que se ve si no se mueve");
        }
        if (texto.isEmpty()) {
            error(campo, "no tiene texto");
            return new TarjetaMarcada(numero, tipo, texto, visual, animacion);
        }
        String cuerpo = tipo == TipoTarjeta.CONTENIDO ? sinTitulares(campo, texto) : texto;
        if (PROHIBIDO.matcher(cuerpo).find()) {
            error(campo, "lleva un título fuera de su sitio, una imagen, un enlace o HTML");
        }
        if (tipo == TipoTarjeta.PREGUNTA) {
            comprobarPregunta(campo, texto);
        }
        if (palabras(texto) > PALABRAS_POR_TARJETA) {
            aviso(campo, "tiene " + palabras(texto) + " palabras; mejor hasta " + PALABRAS_POR_TARJETA);
        }
        return new TarjetaMarcada(numero, tipo, texto, visual, animacion);
    }

    /** Quita «### Antetítulo» y «## Titular», si están arriba y en ese orden, y comprueba su largo. */
    private String sinTitulares(String campo, String texto) {
        String resto = texto;
        boolean titular = false;
        if (resto.startsWith("### ")) {
            resto = quitarLinea(campo, resto, 4, "antetítulo", MAX_ANTETITULO);
        }
        if (resto.startsWith("## ")) {
            titular = true;
            resto = quitarLinea(campo, resto, 3, "titular", MAX_TITULAR);
        }
        if (resto.isEmpty() && !titular) {
            error(campo, "solo tiene antetítulo: falta el titular o el texto");
        }
        return resto;
    }

    private String quitarLinea(String campo, String texto, int marca, String nombre, int maximo) {
        int salto = texto.indexOf('\n');
        String linea = (salto < 0 ? texto : texto.substring(0, salto)).substring(marca).strip();
        if (largo(linea) > maximo) {
            error(campo, "el " + nombre + " tiene " + largo(linea) + " caracteres; como mucho, " + maximo);
        }
        if (linea.indexOf('*') >= 0 || PROHIBIDO.matcher(linea).find()) {
            error(campo, "el " + nombre + " va sin negrita, cursiva, enlaces ni HTML");
        }
        return salto < 0 ? "" : texto.substring(salto + 1).strip();
    }

    /** Un párrafo con la pregunta y, debajo, de 2 a 4 líneas «- Opción | Autor» (el autor, opcional). */
    private void comprobarPregunta(String campo, String texto) {
        List<String> pregunta = new ArrayList<>();
        List<String> opciones = new ArrayList<>();
        boolean desordenada = false;
        boolean dosParrafos = false;
        boolean blanco = false;
        for (String linea : texto.split("\n")) {
            String l = linea.strip();
            if (l.isEmpty()) {
                blanco = true;
            } else if (l.startsWith("- ")) {
                opciones.add(l.substring(2).strip());
            } else {
                desordenada |= !opciones.isEmpty();
                dosParrafos |= blanco && !pregunta.isEmpty();
                pregunta.add(l);
            }
        }
        if (pregunta.isEmpty() || desordenada || dosParrafos) {
            error(campo, "tiene que ser un solo párrafo con la pregunta y, debajo, las opciones («- Texto | Autor»)");
        }
        if (largo(String.join(" ", pregunta)) > MAX_PREGUNTA) {
            error(campo, "la pregunta pasa de " + MAX_PREGUNTA + " caracteres");
        }
        if (opciones.size() < 2 || opciones.size() > 4) {
            error(campo, "tiene " + opciones.size() + " opciones; van de 2 a 4");
        }
        Set<String> textos = new HashSet<>();
        for (String opcion : opciones) {
            String[] partes = opcion.split("\\|", -1);
            String postura = partes[0].strip();
            if (partes.length > 2 || postura.isEmpty() || (partes.length == 2 && partes[1].isBlank())) {
                error(campo, "una opción es «- Texto» o «- Texto | Autor», y dice «- " + opcion + "»");
                continue;
            }
            if (largo(postura) > MAX_OPCION) {
                error(campo, "una opción pasa de " + MAX_OPCION + " caracteres");
            }
            if (partes.length == 2 && largo(partes[1].strip()) > MAX_ANTETITULO) {
                error(campo, "el autor de una opción pasa de " + MAX_ANTETITULO + " caracteres");
            }
            if (!textos.add(postura)) {
                error(campo, "opción repetida: «" + postura + "»");
            }
        }
        if (texto.indexOf('*') >= 0) {
            error(campo, "la pregunta y sus opciones van sin negrita ni cursiva");
        }
    }

    private void comprobarOrden(List<TarjetaMarcada> tarjetas) {
        List<TipoTarjeta> tipos = tarjetas.stream().map(TarjetaMarcada::tipo).toList();
        int contenido = cuantas(tipos, TipoTarjeta.CONTENIDO);
        for (TipoTarjeta unica : List.of(TipoTarjeta.NORI_APERTURA, TipoTarjeta.PREGUNTA, TipoTarjeta.NORI_CIERRE)) {
            if (cuantas(tipos, unica) > 1) {
                error("tarjetas", "hay más de una " + unica);
            }
        }
        if (cuantas(tipos, TipoTarjeta.FINAL) != 1) {
            error("tarjetas", "tiene que haber una [final], y solo una");
        }
        if (contenido < 1 || contenido > MAX_CONTENIDO) {
            error("tarjetas", "hay " + contenido + " de contenido; van de 1 a " + MAX_CONTENIDO);
        }
        // El orden del enum es el de lectura.
        for (int i = 1; i < tipos.size(); i++) {
            if (tipos.get(i).ordinal() < tipos.get(i - 1).ordinal()) {
                error("tarjeta " + (i + 1), "fuera de orden: apertura, pregunta, contenido, final y cierre");
                return;
            }
        }
    }

    private void avisarDeLasCantidades(List<TarjetaMarcada> tarjetas, int nivel) {
        if (nivel < 1 || nivel > RECOMENDADO.length) {
            return;
        }
        int[] r = RECOMENDADO[nivel - 1];
        int contenido = 0;
        int palabras = 0;
        for (TarjetaMarcada t : tarjetas) {
            contenido += t.tipo() == TipoTarjeta.CONTENIDO ? 1 : 0;
            palabras += t.tipo() == TipoTarjeta.CONTENIDO || t.tipo() == TipoTarjeta.FINAL ? palabras(t.texto()) : 0;
        }
        if (contenido < r[0] || contenido > r[1]) {
            aviso("tarjetas", "hay " + contenido + " de contenido; en el nivel " + nivel + " suelen ser "
                    + (r[0] == r[1] ? "" + r[0] : r[0] + " u " + r[1]));
        }
        if (palabras > r[2]) {
            aviso("tarjetas", "suman " + palabras + " palabras; en el nivel " + nivel + ", mejor hasta " + r[2]);
        }
    }

    private static int cuantas(List<TipoTarjeta> tipos, TipoTarjeta tipo) {
        return (int) tipos.stream().filter(t -> t == tipo).count();
    }

    /** Caracteres de verdad: un emoji es uno. */
    private static int largo(String texto) {
        return texto.codePointCount(0, texto.length());
    }

    static int palabras(String texto) {
        return (int) PALABRA.matcher(texto).results().count();
    }

    private void error(String campo, String mensaje) {
        problemas.add(new Problema(Gravedad.ERROR, fichero, campo, mensaje));
    }

    private void aviso(String campo, String mensaje) {
        problemas.add(new Problema(Gravedad.AVISO, fichero, campo, mensaje));
    }
}
