package com.norday;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V42: «monedas» pasa a «puntos» en la descripción de ENFOQUE_TOPE. La
 * migración se ejecuta tal cual está en el fichero (menos los comentarios),
 * igual que UsuarioEquipadoTest con la V29. El @Transactional deshace todo.
 */
@SpringBootTest
@Transactional
class EnfoqueTopePuntosMigracionTest {

    private static final String VIEJA = "Llega al tope de monedas de las sesiones en un día";
    private static final String NUEVA = "Llega al tope de puntos de las sesiones en un día";

    @PersistenceContext
    private EntityManager em;

    @Test
    void conLaDescripcionVieja_laCambiaPorPuntos() throws Exception {
        ponerDescripcion(VIEJA);

        ejecutarMigracion();

        assertEquals(NUEVA, descripcion());
    }

    @Test
    void conOtraDescripcion_noLaToca() throws Exception {
        String otra = "Un texto que alguien cambió a mano";
        ponerDescripcion(otra);

        ejecutarMigracion();

        assertEquals(otra, descripcion());
    }

    private void ponerDescripcion(String texto) {
        em.createNativeQuery("UPDATE logro SET descripcion = ?1 WHERE codigo = 'ENFOQUE_TOPE'")
                .setParameter(1, texto)
                .executeUpdate();
        em.flush();
    }

    private String descripcion() {
        em.flush();
        return (String) em.createNativeQuery("SELECT descripcion FROM logro WHERE codigo = 'ENFOQUE_TOPE'")
                .getSingleResult();
    }

    private void ejecutarMigracion() throws Exception {
        String sql = new ClassPathResource("db/migration/V42__enfoque_tope_puntos.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        em.createNativeQuery(sql.replaceAll("(?m)^--.*$", "").trim()).executeUpdate();
        em.flush();
    }
}
