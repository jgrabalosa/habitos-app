package com.norday;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * El JSON que ya leen y envían las apps instaladas no cambia con Jackson 3:
 * lo sujeta spring.jackson.use-jackson2-defaults.
 */
@SpringBootTest
class ContratoJsonTest {

    record Muestra(String zeta, int numero, boolean alfa) {
    }

    static class Respuesta {
        public String zeta = "z";
        public int numero = 1;
        public boolean alfa = true;
    }

    @Autowired
    private ObjectMapper json;

    @Test
    void losCampos_salenEnElOrdenDeclarado() {
        assertEquals("{\"zeta\":\"z\",\"numero\":1,\"alfa\":true}",
                json.writeValueAsString(new Respuesta()));
    }

    @Test
    void unNullEnUnPrimitivo_seSigueAceptando() {
        assertEquals(new Muestra(null, 0, false),
                json.readValue("{\"zeta\":null,\"numero\":null,\"alfa\":null}", Muestra.class));
    }

    /** Con el perfil staging no se lee application-default.properties. */
    @Test
    void laPropiedad_estaEnLosDosPerfiles() throws Exception {
        for (String perfil : new String[]{"default", "staging"}) {
            assertEquals("true", PropertiesLoaderUtils
                    .loadProperties(new ClassPathResource("application-" + perfil + ".properties"))
                    .getProperty("spring.jackson.use-jackson2-defaults"), perfil);
        }
    }
}
