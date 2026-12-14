package com.norday;

import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V49: las etiquetas de Norday Focus (T-216a). La tabla que genera Hibernate
 * en los tests no tiene el índice único parcial del nombre: aquí se quitan la
 * tabla y la columna que ha creado, se ejecuta la migración tal cual está en
 * el fichero (menos los comentarios), dos veces, y se comprueba lo que solo
 * garantiza la base. El @Transactional lo deshace todo, también el DDL.
 */
@SpringBootTest
@Transactional
class EtiquetasEnfoqueMigracionTest {

    /** {@code unique_violation} de PostgreSQL. */
    private static final String CLAVE_DUPLICADA = "23505";

    @PersistenceContext
    private EntityManager em;

    @Test
    void laMigracion_creaLaTablaYLaColumna_yElNombreEsUnicoEntreLasNoArchivadas() throws Exception {
        int usuario = unUsuario();
        int otro = unUsuario();
        em.createNativeQuery("ALTER TABLE sesion_enfoque DROP COLUMN etiqueta_ref").executeUpdate();
        em.createNativeQuery("DROP TABLE etiqueta_enfoque").executeUpdate();

        ejecutarMigracion();
        ejecutarMigracion();

        int estudio = etiqueta(usuario, "Estudio", false);
        // Archivada, el mismo nombre sí; otro usuario, también.
        etiqueta(usuario, "estudio", true);
        etiqueta(otro, "Estudio", false);
        // La columna de la sesión apunta a la etiqueta.
        assertEquals(1, ((Number) em.createNativeQuery("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'sesion_enfoque' AND column_name = 'etiqueta_ref'
                """).getSingleResult()).intValue());
        assertTrue(estudio > 0);

        // La misma, sin archivar y con otras mayúsculas: la base no la deja.
        Exception fallo = assertThrows(Exception.class, () -> etiqueta(usuario, "ESTUDIO", false));
        assertEquals(CLAVE_DUPLICADA, estadoSql(fallo));
    }

    private int etiqueta(int usuario, String nombre, boolean archivada) {
        Object id = em.createNativeQuery("INSERT INTO etiqueta_enfoque (usuario_ref, nombre, color, archivada, "
                        + "creada_en) VALUES (:u, :n, 'lavanda', :a, now()) RETURNING id")
                .setParameter("u", usuario)
                .setParameter("n", nombre)
                .setParameter("a", archivada)
                .getSingleResult();
        return ((Number) id).intValue();
    }

    private int unUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test V49");
        u.setUsername("test-v49-" + System.nanoTime());
        u.setEmail("test-v49-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        em.persist(u);
        em.flush();
        return u.getUsuarioId();
    }

    private void ejecutarMigracion() throws Exception {
        String sql = new ClassPathResource("db/migration/V49__etiquetas_enfoque.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertEquals(4, sentencias.size(), "las cuatro sentencias de la V49");
        for (String sentencia : sentencias) {
            em.createNativeQuery(sentencia).executeUpdate();
        }
        em.flush();
        em.clear();
    }

    /** El SQLSTATE de la primera {@link SQLException} de la cadena de causas, o null. */
    private static String estadoSql(Throwable fallo) {
        for (Throwable t = fallo; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) return sql.getSQLState();
        }
        return null;
    }
}
