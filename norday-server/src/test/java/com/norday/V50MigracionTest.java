package com.norday;

import com.norday.core.model.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V50 (D-122): las etiquetas de Norday Focus pasan a categorías. La tabla que
 * genera Hibernate ya no tiene etiquetas: se crean con la V49 tal cual, se
 * meten datos, se ejecuta la V50 tal cual, dos veces, y se comprueba a qué
 * categoría va cada sesión y que la tabla de etiquetas desaparece. El
 * @Transactional lo deshace todo, también el DDL.
 */
@SpringBootTest
@Transactional
class V50MigracionTest {

    @PersistenceContext
    private EntityManager em;

    @Test
    void lasEtiquetasPasanACategorias_yLasSesionesDeUnHabitoTomanLaSuya() throws Exception {
        ejecutarV49();
        int a = unUsuario();
        int b = unUsuario();
        int salud = numero("SELECT categoria_id FROM categoria WHERE codigo = 'CAT_SALUD'");
        int deporte = numero("SELECT categoria_id FROM categoria WHERE codigo = 'CAT_DEPORTE'");
        int lecturaPropia = numero("INSERT INTO categoria (nombre, es_global, orden, creador_id, archivada) "
                + "VALUES ('Lectura', false, 0, " + a + ", false) RETURNING categoria_id");
        int correr = numero("INSERT INTO habito (nombre, frecuencia, meta, fecha_inicio, fecha_creacion, "
                + "recordatorio_activo, activo, propietario_id, tipo_id) VALUES ('Correr', 'DIARIO', 1, "
                + "current_date, now(), true, true, " + a + ", " + deporte + ") RETURNING habito_id");

        int conSalud = etiqueta(a, " salud ", "sol", false, 0);
        int conLectura = etiqueta(a, "LECTURA", "menta", false, 1);
        int yoga = etiqueta(a, "Yoga", "menta", false, 2);
        int corta = etiqueta(a, "X", "coral", true, 3);
        int archivadaComoGlobal = etiqueta(a, "Deporte", "cielo", true, 4);
        int deOtro = etiqueta(b, "Lectura", "rosa", false, 0);
        int colorRaro = etiqueta(b, "Raro", "verde", false, 1);

        String sSalud = sesion(a, 0, conSalud, null);
        String sLectura = sesion(a, 1, conLectura, null);
        String sYoga = sesion(a, 2, yoga, null);
        String sCorta = sesion(a, 3, corta, null);
        String sArchivada = sesion(a, 4, archivadaComoGlobal, null);
        String sDeOtro = sesion(b, 5, deOtro, null);
        String sRaro = sesion(b, 6, colorRaro, null);
        String sHabito = sesion(a, 7, null, correr);
        String sNada = sesion(a, 8, null, null);

        ejecutarV50();
        long categoriasTrasLaPrimera = numero("SELECT count(*) FROM categoria");
        ejecutarV50();
        assertEquals(categoriasTrasLaPrimera, numero("SELECT count(*) FROM categoria"),
                "repetirla no crea nada");

        assertEquals(salud, categoriaDe(sSalud), "con el nombre de una global, la global");
        assertEquals(lecturaPropia, categoriaDe(sLectura), "con el de una propia, esa");
        assertEquals(deporte, categoriaDe(sHabito), "la de un hábito, la del hábito");
        assertEquals(0, categoriaDe(sNada));

        int nuevaYoga = categoriaDe(sYoga);
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = " + nuevaYoga
                + " AND nombre = 'Yoga' AND color = '#178F5E' AND creador_id = " + a
                + " AND NOT archivada AND NOT es_global AND codigo IS NULL AND icono IS NULL"
                + " AND descripcion IS NULL"));
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = " + categoriaDe(sCorta)
                + " AND nombre = 'X' AND archivada AND color = '#E0533F'"), "un carácter y archivada, tal cual");
        int deLaArchivada = categoriaDe(sArchivada);
        assertNotEquals(deporte, deLaArchivada, "una archivada no se junta con la global");
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = " + deLaArchivada
                + " AND archivada AND creador_id = " + a));
        assertNotEquals(lecturaPropia, categoriaDe(sDeOtro), "la propia de otro no cuenta");
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = " + categoriaDe(sRaro)
                + " AND color = '#7B63D0'"), "un color que no es de la paleta, lavanda");

        assertEquals(0, numero("SELECT count(*) FROM information_schema.tables "
                + "WHERE table_schema = 'public' AND table_name = 'etiqueta_enfoque'"));
        assertEquals(0, numero("SELECT count(*) FROM information_schema.columns WHERE table_schema = 'public' "
                + "AND table_name = 'sesion_enfoque' AND column_name = 'etiqueta_ref'"));
        assertEquals(0, numero("SELECT count(*) FROM categoria WHERE descripcion LIKE 'etiqueta_enfoque:%'"));
    }

    private int numero(String sql) {
        em.flush();
        Object r = em.createNativeQuery(sql).getSingleResult();
        return r == null ? 0 : ((Number) r).intValue();
    }

    private int etiqueta(int usuario, String nombre, String color, boolean archivada, int orden) {
        return numero("INSERT INTO etiqueta_enfoque (usuario_ref, nombre, color, orden, archivada, creada_en) "
                + "VALUES (" + usuario + ", '" + nombre + "', '" + color + "', " + orden + ", " + archivada
                + ", now()) RETURNING id");
    }

    /** Inserta una sesión con etiqueta o con hábito y devuelve su clave. */
    private String sesion(int usuario, int horas, Integer etiqueta, Integer habito) {
        String clave = java.util.UUID.randomUUID().toString();
        em.createNativeQuery("INSERT INTO sesion_enfoque (usuario_ref, clave, inicio_utc, duracion_seg, "
                        + "duracion_objetivo_min, estado, dia, aporte_estado, minutos_aportados, monedas_aportadas, "
                        + "xp_aportada, creado_en, premio_monedas, premio_xp, premio_tope, modo, etiqueta_ref, "
                        + "destino_tipo, destino_ref) VALUES (:u, CAST(:c AS uuid), "
                        + "now() - make_interval(hours => :h), 1500, 25, 'COMPLETADA', current_date, 'SIN_DESTINO', "
                        + "0, 0, 0, now(), 0, 0, false, 'CUENTA_ATRAS', CAST(:e AS INTEGER), "
                        + "CAST(:t AS VARCHAR(20)), CAST(:d AS BIGINT))")
                .setParameter("u", usuario)
                .setParameter("c", clave)
                .setParameter("h", horas)
                .setParameter("e", etiqueta)
                .setParameter("t", habito == null ? null : "habito")
                .setParameter("d", habito == null ? null : (long) habito)
                .executeUpdate();
        return clave;
    }

    private int categoriaDe(String clave) {
        return numero("SELECT COALESCE(categoria_ref, 0) FROM sesion_enfoque WHERE clave = CAST('" + clave
                + "' AS uuid)");
    }

    private int unUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test V50");
        u.setUsername("test-v50-" + System.nanoTime());
        u.setEmail("test-v50-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        em.persist(u);
        em.flush();
        return u.getUsuarioId();
    }

    /** La V49 tal cual (sin comentarios): la tabla de etiquetas y la columna de la sesión. */
    private void ejecutarV49() throws Exception {
        String sql = new ClassPathResource("db/migration/V49__etiquetas_enfoque.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        for (String sentencia : sentencias) {
            em.createNativeQuery(sentencia).executeUpdate();
        }
        em.flush();
    }

    /** La V50 entera, como la manda Flyway: un solo texto (lleva un bloque DO con «;» dentro). */
    private void ejecutarV50() throws Exception {
        String sql = new ClassPathResource("db/migration/V50__categorias_comunes_cronometro_valoracion.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        em.flush();
        em.unwrap(Session.class).doWork(conexion -> {
            try (var sentencia = conexion.createStatement()) {
                sentencia.execute(sql);
            }
        });
        em.clear();
    }
}
