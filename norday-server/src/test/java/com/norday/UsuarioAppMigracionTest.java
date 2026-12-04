package com.norday;

import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.core.model.Usuario;
import com.norday.enfoque.model.EstadoAporte;
import com.norday.enfoque.model.EstadoSesion;
import com.norday.enfoque.model.SesionEnfoque;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * V47: el relleno de usuario_app. La migración se ejecuta tal cual está en el
 * fichero (menos los comentarios), sobre datos de prueba. El @Transactional
 * deshace todo. La tabla y las columnas de logro las ha creado ya Hibernate, y
 * la migración está escrita para poder correr sobre ellas.
 */
@SpringBootTest
@Transactional
class UsuarioAppMigracionTest {

    @PersistenceContext
    private EntityManager em;

    private int sesiones = 0;

    private Usuario nuevoUsuario(LocalDateTime alta, LocalDateTime ultimoAcceso) {
        Usuario u = new Usuario();
        u.setNombre("Test Apps");
        u.setUsername("test-apps-" + System.nanoTime());
        u.setEmail("test-apps-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(alta);
        u.setUltimoAcceso(ultimoAcceso);
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private void sesion(Usuario u, LocalDate dia) {
        SesionEnfoque s = new SesionEnfoque();
        s.setUsuario(u);
        s.setClave(UUID.randomUUID());
        s.setInicioUtc(dia.atTime(6, 0).plusSeconds(sesiones++));
        s.setDuracionSeg(1500);
        s.setDuracionObjetivoMin(25);
        s.setEstado(EstadoSesion.COMPLETADA);
        s.setDia(dia);
        s.setAporteEstado(EstadoAporte.SIN_DESTINO);
        s.setCreadoEn(dia.atTime(8, 0));
        em.persist(s);
    }

    private Pildora pildora() {
        Pildora p = new Pildora("Titulo " + System.nanoTime(), "Resumen", "Tarjeta uno",
                "Fuente", null, true, LocalDateTime.of(2026, 11, 21, 7, 0));
        p.setCodigo("pildora-apps-" + System.nanoTime());
        em.persist(p);
        return p;
    }

    private void migrar() throws Exception {
        em.flush();
        String sql = new ClassPathResource("db/migration/V47__usuario_app_y_series.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertEquals(7, sentencias.size(), "las siete sentencias de la V47");
        for (String sentencia : sentencias) {
            em.createNativeQuery(sentencia).executeUpdate();
        }
        em.flush();
        em.clear();
    }

    /** "app:primer:ultimo" de cada fila del usuario, por app. */
    private String filas(Usuario u) {
        return (String) em.createNativeQuery(
                        "SELECT COALESCE(string_agg(app || ':' || primer_uso || ':' || ultimo_uso, ',' ORDER BY app), '') "
                                + "FROM usuario_app WHERE usuario_id = ?1")
                .setParameter(1, u.getUsuarioId()).getSingleResult();
    }

    @Test
    void usuarioSinNada_tieneHabitos_conSuFechaDeAlta() throws Exception {
        Usuario sin = nuevoUsuario(LocalDateTime.of(2026, 8, 1, 23, 30), null);
        Usuario conAcceso = nuevoUsuario(LocalDateTime.of(2026, 8, 1, 10, 0), LocalDateTime.of(2026, 12, 3, 9, 0));

        migrar();

        assertEquals("habitos:2026-08-01:2026-08-01", filas(sin));
        assertEquals("habitos:2026-08-01:2026-12-03", filas(conAcceso));
    }

    @Test
    void conSesionesDeFocus_tieneTambienEnfoque_conPrimeraYUltima() throws Exception {
        Usuario u = nuevoUsuario(LocalDateTime.of(2026, 9, 1, 10, 0), null);
        sesion(u, LocalDate.of(2026, 10, 5));
        sesion(u, LocalDate.of(2026, 11, 20));
        sesion(u, LocalDate.of(2026, 10, 9));

        migrar();

        assertEquals("enfoque:2026-10-05:2026-11-20,habitos:2026-09-01:2026-09-01", filas(u));
    }

    @Test
    void conLecturas_tieneTambienConocimiento_conPrimeraYUltima() throws Exception {
        Usuario u = nuevoUsuario(LocalDateTime.of(2026, 9, 1, 10, 0), null);
        Pildora p = pildora();
        em.persist(new LecturaPildora(u, p, UUID.randomUUID(), LocalDate.of(2026, 11, 2),
                LocalDateTime.of(2026, 11, 2, 7, 0)));
        em.persist(new LecturaPildora(u, p, UUID.randomUUID(), LocalDate.of(2026, 11, 28),
                LocalDateTime.of(2026, 11, 28, 7, 0)));

        migrar();

        assertEquals("conocimiento:2026-11-02:2026-11-28,habitos:2026-09-01:2026-09-01", filas(u));
    }

    @Test
    void ejecutarlaOtraVez_noDuplicaNiCambiaNada() throws Exception {
        Usuario u = nuevoUsuario(LocalDateTime.of(2026, 9, 1, 10, 0), LocalDateTime.of(2026, 12, 1, 9, 0));
        sesion(u, LocalDate.of(2026, 10, 5));

        migrar();
        String tras1 = filas(u);
        long filas1 = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM usuario_app").getSingleResult()).longValue();
        assertEquals("enfoque:2026-10-05:2026-10-05,habitos:2026-09-01:2026-12-01", tras1);

        migrar();
        assertEquals(tras1, filas(u));
        assertEquals(filas1, ((Number) em.createNativeQuery("SELECT COUNT(*) FROM usuario_app").getSingleResult()).longValue());
    }
}
