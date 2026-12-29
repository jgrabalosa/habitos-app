package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.TipoTarjeta;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextoPildoraTest {

    private static TarjetaLeida leida(TipoTarjeta tipo, String texto, String svg, String animado) {
        return new TarjetaLeida(tipo, texto, svg, animado);
    }

    private static PildoraTarjeta guardada(TipoTarjeta tipo, String texto, String svg, String animado) {
        PildoraTarjeta tarjeta = new PildoraTarjeta(new Pildora(), 1, texto, tipo);
        tarjeta.setVisualSvg(svg);
        tarjeta.setVisualAnimado(animado);
        return tarjeta;
    }

    @Test
    void elTextoUnidoNoLlevaLoDeNoriNiLaPreguntaNiLasAlmohadillas() {
        assertEquals("Ana Miga\nEl titular\n\nUn párrafo con el #1.\n\nLa idea.", TextoPildora.completo(List.of(
                leida(TipoTarjeta.NORI_APERTURA, "Hola", null, null),
                leida(TipoTarjeta.PREGUNTA, "¿Qué?\n- A\n- B", null, null),
                leida(TipoTarjeta.CONTENIDO, "### Ana Miga\n## El titular\n\nUn párrafo con el #1.", null, null),
                leida(TipoTarjeta.FINAL, "La idea.", null, null),
                leida(TipoTarjeta.NORI_CIERRE, "Adiós", null, null))));
    }

    @Test
    void cambiarElTipoElTextoElDibujoLaAnimacionOElNumeroEsCambiar() {
        List<PildoraTarjeta> antes = List.of(guardada(TipoTarjeta.CONTENIDO, "Uno", "<svg/>", "{}"));
        assertTrue(TextoPildora.iguales(antes, List.of(leida(TipoTarjeta.CONTENIDO, "Uno", "<svg/>", "{}"))));
        assertFalse(TextoPildora.iguales(antes, List.of(leida(TipoTarjeta.FINAL, "Uno", "<svg/>", "{}"))));
        assertFalse(TextoPildora.iguales(antes, List.of(leida(TipoTarjeta.CONTENIDO, "Dos", "<svg/>", "{}"))));
        assertFalse(TextoPildora.iguales(antes, List.of(leida(TipoTarjeta.CONTENIDO, "Uno", null, "{}"))));
        assertFalse(TextoPildora.iguales(antes, List.of(leida(TipoTarjeta.CONTENIDO, "Uno", "<svg/>", null))));
        assertFalse(TextoPildora.iguales(antes, List.of()));
    }
}
