package com.norday;

import com.norday.conocimiento.model.Pildora;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El comando arranca un segundo contexto contra la base que ha creado el de este test: por eso es
 * {@code @SpringBootTest}. Solo se ensaya ({@code --simular}): importar de verdad dejaría filas
 * en la base que comparten los demás tests.
 */
@SpringBootTest
class ImportarContenidoTest {

    private static final Path EJEMPLO = Path.of("../conocimiento/src/test/resources/contenido-ejemplo");

    @Autowired private ApplicationContext contexto;
    @PersistenceContext private EntityManager em;
    @TempDir private Path tmp;

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    private int ejecutar(String... args) {
        bytes.reset();
        return ImportarContenido.ejecutar(args, new PrintStream(bytes, true, StandardCharsets.UTF_8));
    }

    private String salida() {
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private long pildorasDelEjemplo() {
        return em.createQuery("SELECT p FROM Pildora p WHERE p.codigo = 'cocina-pan-duro'", Pildora.class)
                .getResultList().size();
    }

    @Test
    void elEnsayoLoCuentaTodoYNoGuardaNada() {
        long antes = pildorasDelEjemplo();
        // Aunque se pidan un puerto y un create-drop, mandan los del comando.
        int codigo = ejecutar("importar-contenido", EJEMPLO.toString(), "--simular",
                "--server.port=0", "--spring.jpa.hibernate.ddl-auto=create-drop");
        assertEquals(ImportarContenido.BIEN, codigo, salida());
        assertTrue(salida().contains("Píldoras: "), salida());
        assertTrue(salida().contains("ENSAYO: no se ha guardado nada."), salida());
        assertEquals(antes, pildorasDelEjemplo());
    }

    @Test
    void conErroresLosDiceYSaleConDos() throws IOException {
        Files.writeString(tmp.resolve("ramas.yaml"), "ramas: []\n");
        assertEquals(ImportarContenido.CONTENIDO_INVALIDO, ejecutar("importar-contenido", tmp.toString()));
        assertTrue(salida().contains("ERROR ramas.yaml"), salida());
        assertTrue(salida().contains("no se ha cargado nada"), salida());
    }

    @Test
    void malLlamadoNoArrancaNada() {
        assertEquals(ImportarContenido.ERROR, ejecutar("importar-contenido"));
        assertEquals(ImportarContenido.ERROR, ejecutar("importar-contenido", EJEMPLO.toString(), "--simulr"));
        assertTrue(salida().startsWith("Uso: "), salida());
        assertEquals(ImportarContenido.ERROR, ejecutar("importar-contenido", tmp.resolve("no-esta").toString()));
        assertTrue(salida().startsWith("No es una carpeta: "), salida());
    }

    @Test
    void soloEsUnComandoSiLoDiceElPrimerArgumento() {
        assertTrue(ImportarContenido.esPara(new String[]{"importar-contenido"}));
        assertFalse(ImportarContenido.esPara(new String[0]));
        assertFalse(ImportarContenido.esPara(new String[]{"--server.port=0", "importar-contenido"}));
    }

    @Test
    void elServidorNormalSigueConSusTrabajosConHora() {
        assertEquals(1, contexto.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class).size());
    }
}
