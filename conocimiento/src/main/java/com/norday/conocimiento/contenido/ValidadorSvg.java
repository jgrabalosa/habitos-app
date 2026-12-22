package com.norday.conocimiento.contenido;

import org.w3c.dom.Attr;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Comprueba que un dibujo se basta solo y no se mueve: ni código, ni hojas de
 * estilo, ni nada de fuera. Recorre el árbol, no busca cadenas: un rótulo que
 * diga «script» vale.
 */
final class ValidadorSvg {

    private static final String SVG = "http://www.w3.org/2000/svg";
    private static final Set<String> PROHIBIDOS = Set.of("script", "style", "foreignobject", "image", "a",
            "iframe", "object", "embed", "audio", "video", "animate", "animatemotion", "animatetransform",
            "set", "handler", "listener");
    private static final Pattern URL_DE_FUERA = Pattern.compile("url\\(\\s*['\"]?\\s*(?!#)[^\\s'\"]");

    private ValidadorSvg() {}

    /** Lo que no vale, sin repetir; vacía si el dibujo vale. */
    static List<String> problemas(String svg) {
        Element raiz;
        try {
            DocumentBuilder analizador = analizador();
            raiz = analizador.parse(new InputSource(new StringReader(svg))).getDocumentElement();
        } catch (SAXException e) {
            return List.of("no se puede leer como SVG: " + e.getMessage());
        } catch (IOException | ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
        Set<String> problemas = new LinkedHashSet<>();
        if (!SVG.equals(raiz.getNamespaceURI()) || !"svg".equals(raiz.getLocalName())
                || raiz.getAttribute("viewBox").isBlank()) {
            problemas.add("la raíz tiene que ser <svg xmlns=\"" + SVG + "\"> con su viewBox");
        }
        recorrer(raiz.getOwnerDocument(), problemas);
        return List.copyOf(problemas);
    }

    private static DocumentBuilder analizador() throws ParserConfigurationException {
        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setNamespaceAware(true);
        fabrica.setXIncludeAware(false);
        fabrica.setExpandEntityReferences(false);
        fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder analizador = fabrica.newDocumentBuilder();
        // Sin esto, el JDK escribe cada fallo también en la consola.
        analizador.setErrorHandler(new DefaultHandler());
        return analizador;
    }

    private static void recorrer(Node nodo, Set<String> problemas) {
        if (nodo.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE) {
            problemas.add("no puede llevar <?" + nodo.getNodeName() + "?>");
        }
        if (nodo instanceof Element elemento) {
            String nombre = elemento.getLocalName().toLowerCase(Locale.ROOT);
            if (PROHIBIDOS.contains(nombre) || !SVG.equals(elemento.getNamespaceURI())) {
                problemas.add("no puede llevar <" + elemento.getNodeName() + ">");
            }
            NamedNodeMap atributos = elemento.getAttributes();
            for (int i = 0; i < atributos.getLength(); i++) {
                comprobar((Attr) atributos.item(i), problemas);
            }
        }
        for (Node hijo = nodo.getFirstChild(); hijo != null; hijo = hijo.getNextSibling()) {
            recorrer(hijo, problemas);
        }
    }

    private static void comprobar(Attr atributo, Set<String> problemas) {
        if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(atributo.getNamespaceURI())) {
            return;
        }
        String nombre = atributo.getLocalName().toLowerCase(Locale.ROOT);
        String valor = atributo.getValue().strip().toLowerCase(Locale.ROOT);
        boolean deFuera = (nombre.equals("href") && !valor.startsWith("#"))
                || URL_DE_FUERA.matcher(valor).find()
                || valor.contains("javascript:") || valor.contains("data:");
        if (nombre.startsWith("on") || nombre.equals("style") || deFuera) {
            problemas.add("no puede llevar el atributo " + atributo.getName() + "=\""
                    + valor.substring(0, Math.min(40, valor.length())) + "\"");
        }
    }
}
