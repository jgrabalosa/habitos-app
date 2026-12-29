package com.norday.conocimiento.contenido;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ValidadorSvgTest {

    private static String svg(String dentro) {
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" "
                + "viewBox=\"0 0 10 10\">" + dentro + "</svg>";
    }

    @ParameterizedTest
    @ValueSource(strings = {"01-pan-duro-portada.svg", "01-pan-duro-hilos.svg", "01-pan-duro-sitios.svg"})
    void losDelEjemploValen(String fichero) throws IOException {
        assertEquals(List.of(), ValidadorSvg.problemas(Files.readString(Path.of("src", "test", "resources",
                "contenido-ejemplo", "rutas", "cocina", "pan-de-cada-dia", fichero))));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<path d=\"M0 0\" stroke=\"currentColor\" fill=\"none\"/>",
            "<rect fill=\"url(#degradado)\"/>",
            "<rect fill=\"url( '#degradado' )\"/>",
            "<use href=\"#forma\"/>",
            "<use xlink:href=\"#forma\"/>",
            "<text>script, style y https://example.com</text>",
    })
    void loQueVale(String dentro) {
        assertEquals(List.of(), ValidadorSvg.problemas(svg(dentro)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<script>x()</script>",
            "<SCRIPT>x()</SCRIPT>",
            "<style>a{}</style>",
            "<rect style=\"fill:red\"/>",
            "<foreignObject/>",
            "<image/>",
            "<animate attributeName=\"x\"/>",
            "<b xmlns=\"http://www.w3.org/1999/xhtml\"/>",
            "<rect onload=\"x()\"/>",
            "<use href=\"https://example.com/a.svg#b\"/>",
            "<use xlink:href=\"https://example.com/a.svg#b\"/>",
            "<rect fill=\"url(https://example.com/a)\"/>",
            "<rect fill=\"url('//example.com/a')\"/>",
            "<rect fill=\"javascript:x()\"/>",
            "<?xml-stylesheet href=\"a.css\"?>",
            "<rect>",
    })
    void loQueNoVale(String dentro) {
        assertFalse(ValidadorSvg.problemas(svg(dentro)).isEmpty());
    }

    @Test
    void laRaizElDoctypeYLaHojaDeEstiloDeFuera() {
        assertFalse(ValidadorSvg.problemas("<svg xmlns=\"http://www.w3.org/2000/svg\"/>").isEmpty());
        assertFalse(ValidadorSvg.problemas("<svg viewBox=\"0 0 1 1\"/>").isEmpty());
        assertFalse(ValidadorSvg.problemas("<g xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1 1\"/>").isEmpty());
        assertFalse(ValidadorSvg.problemas("<!DOCTYPE svg [<!ENTITY a \"b\">]>" + svg("&a;")).isEmpty());
        assertFalse(ValidadorSvg.problemas("<?xml-stylesheet href=\"a.css\"?>" + svg("")).isEmpty());
        assertEquals(List.of(), ValidadorSvg.problemas("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + svg("")));
    }
}
