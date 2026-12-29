package com.norday.conocimiento.contenido;

import com.norday.conocimiento.contenido.LectorTarjetas.TarjetaMarcada;
import com.norday.conocimiento.model.TipoTarjeta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LectorTarjetasTest {

    private static final Path EJEMPLO = Path.of("src", "test", "resources", "contenido-ejemplo",
            "rutas", "cocina", "pan-de-cada-dia", "01-pan-duro.md");

    private final List<Problema> problemas = new ArrayList<>();

    private static String cuerpo() throws IOException {
        return Files.readString(EJEMPLO).split("---\n", 3)[2];
    }

    /** Falla si el texto a cambiar no está: si no, el test pasaría sin probar nada. */
    private static String cambiar(String texto, String de, String a) {
        assertTrue(texto.contains(de), "no está: " + de);
        return texto.replace(de, a);
    }

    private List<TarjetaMarcada> leer(String cuerpo) {
        problemas.clear();
        return LectorTarjetas.leer("p.md", cuerpo, 1, problemas);
    }

    private static final String MINIMA = "[contenido]\nUna idea.\n+++\n[final]\nLa idea.\n";

    @Test
    void elEjemploSeLeeEnteroYSinAvisos() throws IOException {
        List<TarjetaMarcada> tarjetas = leer(cuerpo());

        assertEquals(List.of(), problemas);
        assertEquals(List.of(TipoTarjeta.NORI_APERTURA, TipoTarjeta.PREGUNTA, TipoTarjeta.CONTENIDO,
                        TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO,
                        TipoTarjeta.FINAL, TipoTarjeta.NORI_CIERRE),
                tarjetas.stream().map(TarjetaMarcada::tipo).toList());
        assertEquals("01-pan-duro-portada.svg", tarjetas.get(0).visual());
        assertNull(tarjetas.get(0).animacion());
        assertEquals("01-pan-duro-sitios.svg", tarjetas.get(4).visual());
        assertEquals("01-pan-duro-sitios.json", tarjetas.get(4).animacion());
        // El texto se guarda tal cual: los # y las opciones los interpreta la app.
        assertTrue(tarjetas.get(3).texto().startsWith("### Bruno Harina\n## El almidón se ordena\n"));
        assertTrue(tarjetas.get(1).texto().endsWith("- Convertirla en otra cosa | Carla Levadura"));
    }

    @Test
    void unaPildoraMinimaSoloAvisa() {
        assertEquals(2, leer(MINIMA).size());
        assertEquals(List.of("AVISO p.md · tarjetas · hay 1 de contenido; en el nivel 1 suelen ser 5"),
                problemas.stream().map(Problema::toString).toList());
    }

    @Test
    void unTitularSinTextoYUnaPreguntaSinAutoresValen() {
        leer("[pregunta]\n¿Tú qué harías?\n- Una cosa\n- Otra | Alguien\n+++\n[contenido]\n## Solo el titular\n+++\n"
                + "[final]\nLa idea.");
        assertTrue(problemas.stream().noneMatch(p -> p.gravedad() == Gravedad.ERROR), problemas::toString);
    }

    @Test
    void doceDeContenidoAvisanYTreceFallan() {
        String una = "[contenido]\nUna idea.\n+++\n";
        leer(una.repeat(12) + "[final]\nLa idea.");
        assertEquals(List.of(Gravedad.AVISO), problemas.stream().map(Problema::gravedad).toList());
        leer(una.repeat(13) + "[final]\nLa idea.");
        assertTrue(problemas.stream().anyMatch(p -> p.gravedad() == Gravedad.ERROR && p.campo().equals("tarjetas")));
    }

    @Test
    void unaTarjetaLargaAvisa() {
        leer(cambiar(MINIMA, "Una idea.", "palabra ".repeat(91)));
        assertTrue(problemas.stream().anyMatch(p -> p.gravedad() == Gravedad.AVISO && p.campo().equals("tarjeta 1")));
        assertTrue(problemas.stream().noneMatch(p -> p.gravedad() == Gravedad.ERROR));
    }

    /** Lo que se cambia del ejemplo, por qué otra cosa, y en qué tarjeta sale el error. */
    @ParameterizedTest
    @CsvSource(delimiter = '¦', quoteCharacter = '`', value = {
            "[nori-cierre] ¦ [nori-adios] ¦ tarjeta 9",
            "[nori-cierre] ¦ Adiós ¦ tarjeta 9",
            "[final] ¦ [contenido] ¦ tarjetas",
            "[nori-cierre] ¦ [final] ¦ tarjetas",
            "[pregunta] ¦ [nori-apertura] ¦ tarjetas",
            "[nori-cierre] ¦ [pregunta] ¦ tarjetas",
            "[nori-cierre] ¦ [contenido] ¦ tarjeta 9",
            "visual=01-pan-duro-hilos.svg ¦ visual=../otro.svg ¦ tarjeta 4",
            "visual=01-pan-duro-hilos.svg ¦ visual=Otro.svg ¦ tarjeta 4",
            "visual=01-pan-duro-hilos.svg ¦ dibujo=otro.svg ¦ tarjeta 4",
            "visual=01-pan-duro-hilos.svg ¦ visual=a.svg visual=b.svg ¦ tarjeta 4",
            "visual=01-pan-duro-hilos.svg ¦ animacion=a.json ¦ tarjeta 4",
            "[final] ¦ [final visual=a.svg] ¦ tarjeta 8",
            "[pregunta] ¦ [pregunta visual=a.svg] ¦ tarjeta 2",
            "## El almidón se ordena ¦ # El almidón se ordena ¦ tarjeta 4",
            "## El almidón se ordena ¦ ## El **almidón** se ordena ¦ tarjeta 4",
            "## El almidón se ordena ¦ ## El almidón se ordena y esto se alarga sin ninguna necesidad hasta pasar de setenta ¦ tarjeta 4",
            "### Bruno Harina ¦ ### Bruno Harina y toda su familia de panaderos ilustres ¦ tarjeta 4",
            "### Bruno Harina ¦ ## Bruno Harina ¦ tarjeta 4",
            "Por eso la miga recién hecha es tierna. ¦ <b>tierna</b> ¦ tarjeta 4",
            "Por eso la miga recién hecha es tierna. ¦ [tierna](https://example.com) ¦ tarjeta 4",
            "[nori-cierre] ¦ [nori-cierre] +++ ¦ tarjeta 9",
            "- Comérmela hoy, aunque no tenga hambre | Ana Miga ¦ Comérmela hoy ¦ tarjeta 2",
            "| Ana Miga ¦ | Ana | Miga ¦ tarjeta 2",
            "| Ana Miga ¦ | ¦ tarjeta 2",
            "- Convertirla en otra cosa | Carla Levadura ¦ - Guardarla y aceptar lo que venga ¦ tarjeta 2",
            "Te queda media barra ¦ Te queda **media** barra ¦ tarjeta 2",
    })
    void loQueNoValeDiceEnQueTarjeta(String de, String a, String campo) throws IOException {
        leer(cambiar(cuerpo(), de, a));
        if (de.startsWith("- Comérmela")) {
            // Quedan dos opciones y la pregunta en dos párrafos.
            assertEquals(1, problemas.size(), problemas::toString);
        }
        assertTrue(problemas.stream().anyMatch(p -> p.gravedad() == Gravedad.ERROR && p.campo().equals(campo)),
                problemas::toString);
    }

    @Test
    void laPreguntaTieneDeDosACuatroOpciones() {
        for (int n : new int[]{0, 1, 5}) {
            StringBuilder opciones = new StringBuilder();
            for (int i = 0; i < n; i++) {
                opciones.append("\n- Opción ").append(i);
            }
            leer("[pregunta]\n¿Tú qué crees?" + opciones + "\n+++\n" + MINIMA);
            assertTrue(problemas.stream().anyMatch(p -> p.mensaje().equals("tiene " + n + " opciones; van de 2 a 4")),
                    problemas::toString);
        }
    }

    @Test
    void salenTodosLosErroresDeUnaVez() throws IOException {
        List<TarjetaMarcada> tarjetas = leer(cambiar(cambiar(cuerpo(), "[final]", "[fin]"),
                "### Bruno Harina", "# Bruno Harina"));
        assertEquals(List.of("tarjeta 4", "tarjeta 8"), problemas.stream().map(Problema::campo).toList());
        // La que no se entiende no sale, y las demás conservan su número.
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 9), tarjetas.stream().map(TarjetaMarcada::numero).toList());
    }
}
