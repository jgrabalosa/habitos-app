package com.norday;

import com.norday.core.model.Usuario;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
import com.norday.gamificacion.service.ProductoService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V43: los sitios nuevos de la casa de Nori (Derecha desaparece, entra
 * Rincon). La migración se ejecuta tal cual está en el fichero (menos los
 * comentarios), sobre datos puestos como estaban antes: los productos con su
 * categoría vieja y lo puesto en usuario_equipado. El @Transactional deshace todo.
 */
@SpringBootTest
@Transactional
class SitiosCasaMigracionTest {

    private static final String MONSTERA = "OBJETO_MONSTERA";
    private static final String BONSAI = "OBJETO_BONSAI";
    private static final String LAMPARA = "OBJETO_LAMPARA_PIE";
    private static final String LIBROS = "OBJETO_PILA_LIBROS";
    private static final String FAROLILLO = "OBJETO_FAROLILLO";

    @Autowired private ProductoService productoService;

    @PersistenceContext
    private EntityManager em;

    /** El sitio de cada producto antes de la V43. */
    @BeforeEach
    void productosComoAntes() {
        // Los objetos retirados en T-111d y T-112a ya no los siembra el initializer: se crean si faltan.
        for (String codigo : List.of(LIBROS, FAROLILLO, MONSTERA, BONSAI, "OBJETO_GIRASOL", LAMPARA)) {
            Long n = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM producto WHERE codigo = ?1")
                    .setParameter(1, codigo).getSingleResult()).longValue();
            if (n == 0) {
                Producto p = new Producto(codigo, codigo, "x", "Derecha", "EQUIPABLE", 300, null);
                p.setActivo(false);
                em.persist(p);
            }
        }
        em.flush();
        categoria(MONSTERA, "Izquierda");
        categoria(BONSAI, "Izquierda");
        categoria("OBJETO_GIRASOL", "Izquierda");
        categoria(LAMPARA, "Derecha");
        categoria(LIBROS, "Derecha");
        categoria(FAROLILLO, "Derecha");
        em.flush();
        em.clear();
    }

    private void categoria(String codigo, String categoria) {
        em.createNativeQuery("UPDATE producto SET categoria = ?1 WHERE codigo = ?2")
                .setParameter(1, categoria).setParameter(2, codigo).executeUpdate();
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Sitios");
        u.setUsername("test-sitios-" + System.nanoTime());
        u.setEmail("test-sitios-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private Producto producto(String codigo) {
        return (Producto) em.createQuery("SELECT p FROM Producto p WHERE p.codigo = :c")
                .setParameter("c", codigo).getSingleResult();
    }

    /** El usuario tiene el objeto; si [puesto], lo tiene puesto en su sitio de antes. */
    private UsuarioProducto tiene(Usuario u, String codigo, boolean puesto) {
        Producto p = producto(codigo);
        UsuarioProducto up = new UsuarioProducto(u, p, 1);
        up.setEquipado(puesto);
        em.persist(up);
        em.flush();
        if (puesto) {
            em.createNativeQuery("INSERT INTO usuario_equipado (usuario_id, categoria, usuario_producto_id) "
                            + "VALUES (?1, ?2, ?3)")
                    .setParameter(1, u.getUsuarioId())
                    .setParameter(2, p.getCategoria())
                    .setParameter(3, up.getUsuarioProductoId())
                    .executeUpdate();
        }
        return up;
    }

    private void migrar() throws Exception {
        em.flush();
        String sql = new ClassPathResource("db/migration/V43__sitios_casa.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertEquals(7, sentencias.size(), "las siete sentencias de la V43");
        for (String sentencia : sentencias) {
            em.createNativeQuery(sentencia).executeUpdate();
        }
        em.flush();
        em.clear();
    }

    /** codigo del objeto puesto en ese sitio, o null. */
    private String puestoEn(Usuario u, String sitio) {
        em.flush();
        List<?> filas = em.createNativeQuery(
                        "SELECT p.codigo FROM usuario_equipado ue "
                                + "JOIN usuario_producto up ON up.usuario_producto_id = ue.usuario_producto_id "
                                + "JOIN producto p ON p.producto_id = up.producto_id "
                                + "WHERE ue.usuario_id = ?1 AND ue.categoria = ?2")
                .setParameter(1, u.getUsuarioId()).setParameter(2, sitio).getResultList();
        assertTrue(filas.size() <= 1);
        return filas.isEmpty() ? null : (String) filas.get(0);
    }

    private boolean equipado(UsuarioProducto up) {
        em.flush();
        em.clear();
        return em.find(UsuarioProducto.class, up.getUsuarioProductoId()).isEquipado();
    }

    private boolean loTiene(Usuario u, UsuarioProducto up) {
        return em.createNativeQuery("SELECT 1 FROM usuario_producto WHERE usuario_producto_id = ?1 AND usuario_id = ?2")
                .setParameter(1, up.getUsuarioProductoId()).setParameter(2, u.getUsuarioId())
                .getResultList().size() == 1;
    }

    private String categoriaDe(String codigo) {
        return (String) em.createNativeQuery("SELECT categoria FROM producto WHERE codigo = ?1")
                .setParameter(1, codigo).getSingleResult();
    }

    private long contar(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    @Test
    void losProductos_cambianDeSitio_yDerechaDesaparece() throws Exception {
        migrar();

        assertEquals("Izquierda", categoriaDe(LAMPARA));
        assertEquals("Rincon", categoriaDe(BONSAI));
        assertEquals("Rincon", categoriaDe(LIBROS));
        assertEquals("Rincon", categoriaDe(FAROLILLO));
        assertEquals("Izquierda", categoriaDe(MONSTERA));
        assertEquals(0, contar("SELECT COUNT(*) FROM producto WHERE categoria = 'Derecha'"));
        assertEquals(0, contar("SELECT COUNT(*) FROM usuario_equipado WHERE categoria = 'Derecha'"));
    }

    @Test
    void monsteraYLamparaPuestas_seQuedaLaMonstera_laLamparaSigueSiendoSuya() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto monstera = tiene(u, MONSTERA, true);
        UsuarioProducto lampara = tiene(u, LAMPARA, true);

        migrar();

        assertEquals(MONSTERA, puestoEn(u, "Izquierda"));
        assertNull(puestoEn(u, "Rincon"));
        assertTrue(equipado(monstera));
        assertFalse(equipado(lampara));
        assertTrue(loTiene(u, lampara));
    }

    @Test
    void bonsaiYLibrosPuestos_seQuedanLosLibrosEnRincon_elBonsaiSigueSiendoSuyo() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto bonsai = tiene(u, BONSAI, true);
        UsuarioProducto libros = tiene(u, LIBROS, true);

        migrar();

        assertEquals(LIBROS, puestoEn(u, "Rincon"));
        assertNull(puestoEn(u, "Izquierda"));
        assertTrue(equipado(libros));
        assertFalse(equipado(bonsai));
        assertTrue(loTiene(u, bonsai));
    }

    @Test
    void bonsaiYFarolilloPuestos_seQuedaElFarolilloEnRincon() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto bonsai = tiene(u, BONSAI, true);
        UsuarioProducto farolillo = tiene(u, FAROLILLO, true);

        migrar();

        assertEquals(FAROLILLO, puestoEn(u, "Rincon"));
        assertTrue(equipado(farolillo));
        assertFalse(equipado(bonsai));
    }

    @Test
    void soloLaLampara_laTienePuestaEnIzquierda() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto lampara = tiene(u, LAMPARA, true);

        migrar();

        assertEquals(LAMPARA, puestoEn(u, "Izquierda"));
        assertTrue(equipado(lampara));
    }

    @Test
    void soloElBonsai_loTienePuestoEnRincon() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto bonsai = tiene(u, BONSAI, true);

        migrar();

        assertEquals(BONSAI, puestoEn(u, "Rincon"));
        assertNull(puestoEn(u, "Izquierda"));
        assertTrue(equipado(bonsai));
    }

    @Test
    void bonsaiYLampara_ambosSeQuedan_cadaUnoEnSuSitioNuevo() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto bonsai = tiene(u, BONSAI, true);
        UsuarioProducto lampara = tiene(u, LAMPARA, true);

        migrar();

        assertEquals(BONSAI, puestoEn(u, "Rincon"));
        assertEquals(LAMPARA, puestoEn(u, "Izquierda"));
        assertTrue(equipado(bonsai));
        assertTrue(equipado(lampara));
    }

    @Test
    void monsteraYLibros_cadaUnoEnSuSitio() throws Exception {
        Usuario u = nuevoUsuario();
        tiene(u, MONSTERA, true);
        tiene(u, LIBROS, true);

        migrar();

        assertEquals(MONSTERA, puestoEn(u, "Izquierda"));
        assertEquals(LIBROS, puestoEn(u, "Rincon"));
    }

    @Test
    void nadiePierdeNingunObjeto_yEjecutarlaOtraVezNoCambiaNada() throws Exception {
        Usuario a = nuevoUsuario();
        Usuario b = nuevoUsuario();
        Usuario c = nuevoUsuario();
        tiene(a, MONSTERA, true);
        tiene(a, LAMPARA, true);
        tiene(b, BONSAI, true);
        tiene(b, LIBROS, true);
        tiene(b, FAROLILLO, false);
        tiene(c, LAMPARA, true);
        tiene(c, BONSAI, true);
        long antes = contar("SELECT COUNT(*) FROM usuario_producto");

        migrar();
        assertEquals(antes, contar("SELECT COUNT(*) FROM usuario_producto"));
        String tras1 = foto();

        migrar();
        assertEquals(antes, contar("SELECT COUNT(*) FROM usuario_producto"));
        assertEquals(tras1, foto());
    }

    @Test
    void equiparElFarolilloAQuienTieneLosLibros_quitaLosLibros_yaEnRincon() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto libros = tiene(u, LIBROS, true);
        UsuarioProducto farolillo = tiene(u, FAROLILLO, false);
        migrar();
        assertEquals(LIBROS, puestoEn(u, "Rincon"));

        productoService.equiparProducto(em.find(Usuario.class, u.getUsuarioId()),
                producto(FAROLILLO).getProductoId());

        assertEquals(FAROLILLO, puestoEn(u, "Rincon"));
        assertTrue(equipado(farolillo));
        assertFalse(equipado(libros));
    }

    /** Todo lo puesto y lo equipado de los usuarios de prueba, en un texto comparable. */
    private String foto() {
        em.flush();
        return em.createNativeQuery(
                        "SELECT string_agg(ue.usuario_id || ':' || ue.categoria || ':' || ue.usuario_producto_id, ',' "
                                + "ORDER BY ue.usuario_id, ue.categoria) FROM usuario_equipado ue "
                                + "JOIN usuario u ON u.usuario_id = ue.usuario_id WHERE u.username LIKE 'test-sitios-%'")
                .getSingleResult() + "|"
                + em.createNativeQuery(
                        "SELECT string_agg(up.usuario_producto_id || ':' || up.equipado, ',' "
                                + "ORDER BY up.usuario_producto_id) FROM usuario_producto up "
                                + "JOIN usuario u ON u.usuario_id = up.usuario_id WHERE u.username LIKE 'test-sitios-%'")
                .getSingleResult();
    }
}
