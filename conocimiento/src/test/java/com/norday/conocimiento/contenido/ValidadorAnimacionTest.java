package com.norday.conocimiento.contenido;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ValidadorAnimacionTest {

    private static String ejemplo() throws IOException {
        return Files.readString(Path.of("src", "test", "resources", "contenido-ejemplo",
                "rutas", "cocina", "pan-de-cada-dia", "01-pan-duro-sitios.json"));
    }

    private static String cambiar(String texto, String de, String a) {
        assertTrue(texto.contains(de), "no está: " + de);
        return texto.replace(de, a);
    }

    @Test
    void laDelEjemploValeYSusColoresCambian() throws IOException {
        assertEquals(List.of(), ValidadorAnimacion.problemas(ejemplo()));
        assertEquals(0, ValidadorAnimacion.coloresFijos(ejemplo()));
    }

    @Test
    void unColorSinSuNombreValePeroSeCuenta() throws IOException {
        String json = cambiar(ejemplo(), "\"nm\":\"exito\"", "\"nm\":\"verde\"");
        assertEquals(List.of(), ValidadorAnimacion.problemas(json));
        assertEquals(1, ValidadorAnimacion.coloresFijos(json));
    }

    /** Qué se cambia del ejemplo y qué dice el error. */
    @ParameterizedTest
    @CsvSource(delimiter = '¦', quoteCharacter = '`', value = {
            "\"v\": \"5.7.0\" ¦ \"v\": 5 ¦ «v»",
            "\"w\": 320 ¦ \"w\": 0 ¦ «w»",
            "\"h\": 200 ¦ \"alto\": 200 ¦ «h»",
            "\"fr\": 30 ¦ \"fr\": \"30\" ¦ «fr»",
            "\"op\": 90, \"w\" ¦ \"op\": 0, \"w\" ¦ «ip» y «op»",
            "\"op\": 90, \"w\" ¦ \"op\": 601, \"w\" ¦ 20 segundos",
            "\"assets\": [] ¦ \"assets\": [{\"id\":\"i\",\"u\":\"\",\"p\":\"foto.png\"}] ¦ de fuera",
            "\"assets\": [] ¦ \"assets\": [{\"id\":\"i\",\"p\":\"data:image/png;base64,AA\"}] ¦ de fuera",
            "\"assets\": [] ¦ \"assets\": [{\"id\":\"i\",\"layers\":[{\"ty\":5}]}] ¦ capa de texto",
            "\"ty\":4,\"ind\":1 ¦ \"ty\":5,\"ind\":1 ¦ capa de texto",
            "\"ty\":4,\"ind\":1 ¦ \"ty\":2,\"ind\":1 ¦ no se admite",
            "\"r\":{\"a\":0,\"k\":0},\"p\":{\"a\":0,\"k\":[120,35,0]} ¦ \"r\":{\"a\":0,\"k\":0,\"x\":\"time*90\"},\"p\":{\"a\":0,\"k\":[120,35,0]} ¦ expresión",
    })
    void loQueNoVale(String de, String a, String dice) throws IOException {
        List<String> problemas = ValidadorAnimacion.problemas(cambiar(ejemplo(), de, a));
        assertEquals(1, problemas.size(), problemas::toString);
        assertTrue(problemas.getFirst().contains(dice), problemas::toString);
    }

    @Test
    void veinteSegundosJustosValen() throws IOException {
        assertEquals(List.of(), ValidadorAnimacion.problemas(cambiar(ejemplo(), "\"op\": 90, \"w\"", "\"op\": 600, \"w\"")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "hola", "{\"v\":", "{} {}"})
    void loQueNoEsUnaAnimacion(String json) {
        assertFalse(ValidadorAnimacion.problemas(json).isEmpty());
    }

    @Test
    void sinCapas() {
        assertEquals(List.of("«layers» tiene que ser una lista con alguna capa"), ValidadorAnimacion.problemas(
                "{\"v\":\"5\",\"w\":1,\"h\":1,\"fr\":30,\"ip\":0,\"op\":30,\"layers\":[]}"));
    }
}
