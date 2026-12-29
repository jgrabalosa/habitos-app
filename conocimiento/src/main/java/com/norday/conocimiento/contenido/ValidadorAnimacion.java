package com.norday.conocimiento.contenido;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Comprueba que una animación (Lottie, en JSON) se basta sola: sin imágenes,
 * sin nada de fuera, sin expresiones y sin letra (que va en trazos). El peso
 * (256 KB) lo mira quien lee el fichero, antes de abrirlo.
 */
final class ValidadorAnimacion {

    static final double SEGUNDOS_MAXIMO = 20;

    /** Los nombres con los que un relleno o un trazo pide su color a la app. */
    static final Set<String> COLORES = Set.of("texto", "acento", "exito");

    /** Precomposición, color sólido, capa nula y formas. Fuera: imagen (2), texto (5), audio, vídeo… */
    private static final Set<Integer> CAPAS = Set.of(0, 1, 3, 4);

    private static final ObjectReader JSON = new ObjectMapper().readerFor(JsonNode.class)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private ValidadorAnimacion() {}

    /** Lo que no vale, sin repetir; vacía si la animación vale. */
    static List<String> problemas(String json) {
        JsonNode raiz = leer(json);
        if (raiz == null || !raiz.isObject()) {
            return List.of("no es un JSON válido de una animación");
        }
        Set<String> problemas = new LinkedHashSet<>();
        if (!raiz.path("v").isTextual()) {
            problemas.add("falta «v», la versión, o no es un texto");
        }
        for (String campo : List.of("w", "h", "fr")) {
            if (!raiz.path(campo).isNumber() || raiz.path(campo).asDouble() <= 0) {
                problemas.add("«" + campo + "» tiene que ser un número mayor que 0");
            }
        }
        double inicio = raiz.path("ip").asDouble();
        double fin = raiz.path("op").asDouble();
        double cuadros = raiz.path("fr").asDouble();
        if (!raiz.path("ip").isNumber() || !raiz.path("op").isNumber() || fin <= inicio) {
            problemas.add("«ip» y «op» tienen que ser números, y «op» el mayor");
        } else if (cuadros > 0 && (fin - inicio) / cuadros > SEGUNDOS_MAXIMO) {
            problemas.add("dura más de " + (int) SEGUNDOS_MAXIMO + " segundos");
        }
        if (!raiz.path("layers").isArray() || raiz.path("layers").isEmpty()) {
            problemas.add("«layers» tiene que ser una lista con alguna capa");
        }
        for (JsonNode recurso : raiz.path("assets")) {
            if (!recurso.path("p").asText().isEmpty() || !recurso.path("u").asText().isEmpty()) {
                problemas.add("lleva una imagen o un recurso de fuera («assets» con «p» o «u»)");
            }
        }
        recorrer(raiz, problemas);
        return List.copyOf(problemas);
    }

    /** Las figuras cuyo color la app no puede cambiar. No es un error: ese color se queda fijo. */
    static int coloresFijos(String json) {
        JsonNode raiz = leer(json);
        return raiz == null ? 0 : contarColoresFijos(raiz);
    }

    private static void recorrer(JsonNode nodo, Set<String> problemas) {
        if (nodo.isObject()) {
            if (nodo.path("x").isTextual()) {
                problemas.add("lleva una expresión («x» con código)");
            }
            for (JsonNode capa : nodo.path("layers")) {
                if (!capa.path("ty").isInt() || !CAPAS.contains(capa.path("ty").asInt())) {
                    problemas.add(capa.path("ty").asInt(-1) == 5
                            ? "lleva una capa de texto (ty 5): la letra va en trazos"
                            : "lleva una capa que no se admite (ty " + capa.path("ty") + ")");
                }
            }
        }
        for (JsonNode hijo : nodo) {
            recorrer(hijo, problemas);
        }
    }

    private static int contarColoresFijos(JsonNode nodo) {
        String tipo = nodo.path("ty").isTextual() ? nodo.path("ty").asText() : "";
        boolean plano = tipo.equals("fl") || tipo.equals("st");
        boolean degradado = tipo.equals("gf") || tipo.equals("gs");
        int cuenta = degradado || (plano && !COLORES.contains(nodo.path("nm").asText())) ? 1 : 0;
        for (JsonNode hijo : nodo) {
            cuenta += contarColoresFijos(hijo);
        }
        return cuenta;
    }

    private static JsonNode leer(String json) {
        try {
            return JSON.readTree(json);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
