package com.norday;

import com.norday.core.model.Usuario;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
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
 * V46: las casillas del cuarto de Nori (T-111d). La migración se ejecuta tal
 * cual está en el fichero (menos los comentarios), sobre datos puestos como
 * estaban tras la V43: los productos con su categoría de entonces y lo puesto
 * en usuario_equipado. El @Transactional deshace todo.
 */
@SpringBootTest
@Transactional
class CasillasCuartoMigracionTest {

    private static final String REDONDA = "OBJETO_ALFOMBRA_REDONDA";
    private static final String ESTERA = "OBJETO_ESTERA_HOJAS";
    private static final String COJIN = "OBJETO_COJIN_GRANDE";
    private static final String MONSTERA = "OBJETO_MONSTERA";
    private static final String GIRASOL = "OBJETO_GIRASOL";
    private static final String BONSAI = "OBJETO_BONSAI";
    private static final String LAMPARA = "OBJETO_LAMPARA_PIE";
    private static final String LIBROS = "OBJETO_PILA_LIBROS";
    private static final String FAROLILLO = "OBJETO_FAROLILLO";
    private static final String BANDERINES = "OBJETO_BANDERINES";
    private static final String LUCES = "OBJETO_LUCES_INVIERNO";

    @PersistenceContext
    private EntityManager em;

    /**
     * Los productos como estaban tras la V43. Los cinco retirados en T-111d y
     * los cinco de T-112a (estera, monstera, girasol, lámpara de pie y bonsái)
     * ya no se siembran en una BD limpia (el initializer no los crea): se crean
     * aquí si faltan.
     */
    @BeforeEach
    void productosComoTrasLaV43() {
        categoria(REDONDA, "Suelo");
        asegurar(ESTERA, "Suelo");
        asegurar(MONSTERA, "Izquierda");
        asegurar(GIRASOL, "Izquierda");
        asegurar(LAMPARA, "Izquierda");
        asegurar(BONSAI, "Rincon");
        asegurar(COJIN, "Suelo");
        asegurar(LIBROS, "Rincon");
        asegurar(FAROLILLO, "Rincon");
        asegurar(BANDERINES, "Arriba");
        asegurar(LUCES, "Arriba");
        em.flush();
        em.clear();
    }

    private void asegurar(String codigo, String categoria) {
        Long n = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM producto WHERE codigo = ?1")
                .setParameter(1, codigo).getSingleResult()).longValue();
        if (n == 0) {
            Producto p = new Producto(codigo, codigo, "x", categoria, "EQUIPABLE", 300, null);
            p.setActivo(false);
            em.persist(p);
            em.flush();
        }
        categoria(codigo, categoria);
    }

    private void categoria(String codigo, String categoria) {
        em.createNativeQuery("UPDATE producto SET categoria = ?1 WHERE codigo = ?2")
                .setParameter(1, categoria).setParameter(2, codigo).executeUpdate();
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Casillas");
        u.setUsername("test-casillas-" + System.nanoTime());
        u.setEmail("test-casillas-" + System.nanoTime() + "@example.com");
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
        return tiene(u, producto(codigo), puesto);
    }

    private UsuarioProducto tiene(Usuario u, Producto p, boolean puesto) {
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

    /** El usuario tiene un fondo puesto, como antes. */
    private UsuarioProducto tieneFondoPuesto(Usuario u) {
        Producto f = new Producto("FONDO_TEST_" + System.nanoTime(), "Fondo", "x", "Fondo", "EQUIPABLE", 1000, null);
        em.persist(f);
        em.flush();
        return tiene(u, f, true);
    }

    private void migrar() throws Exception {
        em.flush();
        String sql = new ClassPathResource("db/migration/V46__casillas_cuarto.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertEquals(11, sentencias.size(), "las once sentencias de la V46");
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

    private void sinNadaEnLosSitiosViejos() {
        assertEquals(0, contar("SELECT COUNT(*) FROM usuario_equipado WHERE categoria IN "
                + "('Suelo', 'Izquierda', 'Derecha', 'Rincon', 'Arriba', 'Fondo')"));
    }

    private UsuarioProducto ponerPrenda(Usuario u, String codigo, String sitio) {
        Producto p = producto(codigo);
        UsuarioProducto up = new UsuarioProducto(u, p, 1);
        up.setEquipado(true);
        em.persist(up);
        em.flush();
        em.createNativeQuery("INSERT INTO usuario_equipado (usuario_id, categoria, usuario_producto_id) "
                        + "VALUES (?1, ?2, ?3)")
                .setParameter(1, u.getUsuarioId()).setParameter(2, sitio)
                .setParameter(3, up.getUsuarioProductoId()).executeUpdate();
        return up;
    }

    @Test
    void losSeisProductos_quedanEnSuCasillaNueva() throws Exception {
        migrar();

        assertEquals("alfombra", categoriaDe(REDONDA));
        assertEquals("alfombra", categoriaDe(ESTERA));
        assertEquals("planta", categoriaDe(MONSTERA));
        assertEquals("planta", categoriaDe(GIRASOL));
        assertEquals("planta", categoriaDe(BONSAI));
        assertEquals("lampara_leer", categoriaDe(LAMPARA));
    }

    @Test
    void laAlfombraPuestaEnSuelo_pasaAAlfombra() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto redonda = tiene(u, REDONDA, true);
        Usuario v = nuevoUsuario();
        UsuarioProducto estera = tiene(v, ESTERA, true);

        migrar();

        assertEquals(REDONDA, puestoEn(u, "alfombra"));
        assertTrue(equipado(redonda));
        assertEquals(ESTERA, puestoEn(v, "alfombra"));
        assertTrue(equipado(estera));
        assertNull(puestoEn(u, "Suelo"));
    }

    @Test
    void monsteraEnIzquierda_pasaAPlanta_yLaLamparaALamparaLeer() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto monstera = tiene(u, MONSTERA, true);
        Usuario v = nuevoUsuario();
        UsuarioProducto lampara = tiene(v, LAMPARA, true);

        migrar();

        assertEquals(MONSTERA, puestoEn(u, "planta"));
        assertTrue(equipado(monstera));
        assertEquals(LAMPARA, puestoEn(v, "lampara_leer"));
        assertTrue(equipado(lampara));
    }

    @Test
    void bonsaiSoloEnRincon_pasaAPlanta() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto bonsai = tiene(u, BONSAI, true);

        migrar();

        assertEquals(BONSAI, puestoEn(u, "planta"));
        assertTrue(equipado(bonsai));
    }

    @Test
    void girasolEnIzquierdaYBonsaiEnRincon_seQuedaElGirasol_elBonsaiSigueSiendoSuyo() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto girasol = tiene(u, GIRASOL, true);
        UsuarioProducto bonsai = tiene(u, BONSAI, true);

        migrar();

        assertEquals(GIRASOL, puestoEn(u, "planta"));
        assertTrue(equipado(girasol));
        assertFalse(equipado(bonsai));
        assertTrue(loTiene(u, bonsai));
        sinNadaEnLosSitiosViejos();
    }

    @Test
    void monsteraEnIzquierdaYBonsaiEnRincon_seQuedaLaMonstera() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto monstera = tiene(u, MONSTERA, true);
        UsuarioProducto bonsai = tiene(u, BONSAI, true);

        migrar();

        assertEquals(MONSTERA, puestoEn(u, "planta"));
        assertTrue(equipado(monstera));
        assertFalse(equipado(bonsai));
    }

    @Test
    void lamparaYBonsai_noChocan_cadaUnoEnSuCasilla() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto lampara = tiene(u, LAMPARA, true);
        UsuarioProducto bonsai = tiene(u, BONSAI, true);

        migrar();

        assertEquals(LAMPARA, puestoEn(u, "lampara_leer"));
        assertEquals(BONSAI, puestoEn(u, "planta"));
        assertTrue(equipado(lampara));
        assertTrue(equipado(bonsai));
    }

    @Test
    void lasQueSeQuedanSinCasilla_dejanDeEstarPuestas_ySiguenSiendoSuyas() throws Exception {
        List<UsuarioProducto> ups = List.of(
                tiene(nuevoUsuario(), LIBROS, true), tiene(nuevoUsuario(), FAROLILLO, true),
                tiene(nuevoUsuario(), COJIN, true), tiene(nuevoUsuario(), BANDERINES, true),
                tiene(nuevoUsuario(), LUCES, true));
        UsuarioProducto fondo = tieneFondoPuesto(nuevoUsuario());

        migrar();

        for (UsuarioProducto up : ups) {
            assertFalse(equipado(up), "producto " + up.getUsuarioProductoId());
            assertEquals(1, contar("SELECT COUNT(*) FROM usuario_producto WHERE usuario_producto_id = "
                    + up.getUsuarioProductoId()));
        }
        assertFalse(equipado(fondo));
        assertEquals(1, contar("SELECT COUNT(*) FROM usuario_producto WHERE usuario_producto_id = "
                + fondo.getUsuarioProductoId()));
        sinNadaEnLosSitiosViejos();
    }

    @Test
    void lasPrendasPuestas_noSeTocan() throws Exception {
        Usuario u = nuevoUsuario();
        UsuarioProducto gorro = ponerPrenda(u, "PRENDA_GORRO_LANA", "Cabeza");
        UsuarioProducto bufanda = ponerPrenda(u, "PRENDA_BUFANDA", "Cuerpo");
        tiene(u, COJIN, true);

        migrar();

        assertEquals("PRENDA_GORRO_LANA", puestoEn(u, "Cabeza"));
        assertEquals("PRENDA_BUFANDA", puestoEn(u, "Cuerpo"));
        assertTrue(equipado(gorro));
        assertTrue(equipado(bufanda));
    }

    @Test
    void ejecutarlaDosVeces_daLoMismoQueUna_yNadiePierdeNingunObjeto() throws Exception {
        Usuario a = nuevoUsuario();
        Usuario b = nuevoUsuario();
        Usuario c = nuevoUsuario();
        Usuario d = nuevoUsuario();
        tiene(a, REDONDA, true);
        tiene(a, MONSTERA, true);
        tiene(c, LAMPARA, true);
        tiene(b, GIRASOL, true);
        tiene(b, BONSAI, true);
        tiene(b, COJIN, false);
        tiene(c, BONSAI, true);
        tiene(c, BANDERINES, true);
        tieneFondoPuesto(d);
        ponerPrenda(d, "PRENDA_GORRO_LANA", "Cabeza");
        long antes = contar("SELECT COUNT(*) FROM usuario_producto");

        migrar();
        assertEquals(antes, contar("SELECT COUNT(*) FROM usuario_producto"));
        String tras1 = foto();
        sinNadaEnLosSitiosViejos();

        migrar();
        assertEquals(antes, contar("SELECT COUNT(*) FROM usuario_producto"));
        assertEquals(tras1, foto());
        sinNadaEnLosSitiosViejos();
    }

    /** Todo lo puesto y lo equipado de los usuarios de prueba, en un texto comparable. */
    private String foto() {
        em.flush();
        return em.createNativeQuery(
                        "SELECT string_agg(ue.usuario_id || ':' || ue.categoria || ':' || ue.usuario_producto_id, ',' "
                                + "ORDER BY ue.usuario_id, ue.categoria) FROM usuario_equipado ue "
                                + "JOIN usuario u ON u.usuario_id = ue.usuario_id WHERE u.username LIKE 'test-casillas-%'")
                .getSingleResult() + "|"
                + em.createNativeQuery(
                        "SELECT string_agg(up.usuario_producto_id || ':' || up.equipado, ',' "
                                + "ORDER BY up.usuario_producto_id) FROM usuario_producto up "
                                + "JOIN usuario u ON u.usuario_id = up.usuario_id WHERE u.username LIKE 'test-casillas-%'")
                .getSingleResult();
    }
}
