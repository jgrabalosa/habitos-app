package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.config.CatalogoGamificacionInitializer;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.dto.OfertaDTO;
import com.norday.gamificacion.repository.IOfertaDAO;
import com.norday.gamificacion.repository.IProductoDAO;
import com.norday.gamificacion.service.RelojTienda;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los once objetos de la casa de Nori (T-068a) y la alfombra de regalo. Los
 * siembra el initializer: cada uno es un equipable de su sitio (Suelo,
 * Izquierda, Derecha, Arriba), con su colección, su precio y la versión 0.65.0.
 * Las luces de invierno llevan oferta; el resto se vende siempre. La alfombra
 * se regala al elegir identidad, pero solo a un core 0.65.0 o más.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ObjetosCasaCatalogoTest {

    /** codigo → {sitio, coleccion, precio, hasta o null}. */
    private static final Map<String, Object[]> OBJETOS = new LinkedHashMap<>();
    static {
        OBJETOS.put("OBJETO_ALFOMBRA_REDONDA", new Object[]{"Suelo", "CASA", 0, null});
        OBJETOS.put("OBJETO_COJIN_GRANDE", new Object[]{"Suelo", "CASA", 300, null});
        OBJETOS.put("OBJETO_ESTERA_HOJAS", new Object[]{"Suelo", "CASA", 300, null});
        OBJETOS.put("OBJETO_MONSTERA", new Object[]{"Izquierda", "CASA", 500, null});
        OBJETOS.put("OBJETO_BONSAI", new Object[]{"Izquierda", "CASA", 750, null});
        OBJETOS.put("OBJETO_GIRASOL", new Object[]{"Izquierda", "CASA", 300, null});
        OBJETOS.put("OBJETO_LAMPARA_PIE", new Object[]{"Derecha", "CASA", 750, null});
        OBJETOS.put("OBJETO_PILA_LIBROS", new Object[]{"Derecha", "CASA", 300, null});
        OBJETOS.put("OBJETO_FAROLILLO", new Object[]{"Derecha", "CASA", 500, null});
        OBJETOS.put("OBJETO_BANDERINES", new Object[]{"Arriba", "CASA", 500, null});
        OBJETOS.put("OBJETO_LUCES_INVIERNO", new Object[]{"Arriba", "INVIERNO_2026", 400, LocalDate.of(2027, 2, 28)});
    }

    private static final String ALFOMBRA = "OBJETO_ALFOMBRA_REDONDA";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private IProductoDAO productoDAO;
    @Autowired private IOfertaDAO ofertaDAO;
    @Autowired private CatalogoGamificacionInitializer inicializador;

    @MockitoSpyBean
    private RelojTienda reloj;

    @PersistenceContext
    private EntityManager em;

    @AfterEach
    void restaurarReloj() {
        // El spy es compartido por el contexto de test: volver al reloj real.
        doCallRealMethod().when(reloj).ahora();
    }

    private void hoyUtc(String instante) {
        doReturn(Instant.parse(instante)).when(reloj).ahora();
    }

    @Test
    void losOnce_seCreanUnaVez_conSuSitioColeccionPrecioYOferta() {
        inicializador.run();
        inicializador.run();
        em.flush();
        LocalDate hoyUtc = LocalDate.now(ZoneOffset.UTC);
        OBJETOS.forEach((codigo, e) -> {
            Long filas = em.createQuery("SELECT COUNT(p) FROM Producto p WHERE p.codigo = :c", Long.class)
                    .setParameter("c", codigo).getSingleResult();
            assertEquals(1L, filas, codigo);
            Producto p = productoDAO.findByCodigo(codigo);
            assertTrue(p.isActivo(), codigo + " no se retira: está en el catálogo del motor");
            assertNull(p.getOrigenApp(), codigo);
            assertEquals("EQUIPABLE", p.getTipo(), codigo);
            assertEquals(e[0], p.getCategoria(), codigo);
            assertEquals(e[1], p.getColeccion(), codigo);
            assertEquals((int) (Integer) e[2], p.getPrecio(), codigo);
            assertEquals("0.65.0", p.getVersionMinimaCore(), codigo);
            assertFalse(p.getDescripcion().isBlank(), codigo);

            List<OfertaDTO> ofertas = ofertaDAO.deProducto(p.getProductoId());
            if (e[3] == null) {
                assertTrue(ofertas.isEmpty(), codigo + " se vende siempre");
            } else {
                assertEquals(1, ofertas.size(), codigo);
                assertEquals(e[3], ofertas.get(0).hasta(), codigo);
                assertEquals((Integer) e[2], ofertas.get(0).precio(), codigo);
                assertTrue(ofertas.get(0).incluye(hoyUtc), codigo + " ya se vende hoy");
            }
        });
    }

    @Test
    void unCoreAnterior_noLosVe_yConElCore065_si() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());

        JsonNode nuevo = json.readTree(catalogo(token, "0.65.0"));
        for (String codigo : OBJETOS.keySet()) {
            assertTrue(StreamSupport.stream(nuevo.spliterator(), false)
                    .anyMatch(n -> codigo.equals(n.get("codigo").asText())), codigo + " con 0.65.0");
        }
        for (String viejo : new String[]{"0.63.0", null}) {
            String cuerpo = catalogo(token, viejo);
            for (String codigo : OBJETOS.keySet()) {
                assertFalse(cuerpo.contains(codigo), codigo + " con el core " + viejo);
            }
        }
    }

    @Test
    void comprarYEquipar_enSuelo_sustituye_yUnFondoNoLoMueve() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        darPuntos(usuario, 3000);
        int cojin = comprar(usuario, token, "OBJETO_COJIN_GRANDE");
        int estera = comprar(usuario, token, "OBJETO_ESTERA_HOJAS");
        int atardecer = comprar(usuario, token, "FONDO_ATARDECER");
        assertNull(puestoEn(usuario, "Suelo"), "comprar no pone");

        accion("equipar", usuario, token, cojin);
        assertEquals("OBJETO_COJIN_GRANDE", puestoEn(usuario, "Suelo"));
        accion("equipar", usuario, token, estera);
        assertEquals("OBJETO_ESTERA_HOJAS", puestoEn(usuario, "Suelo"));
        assertEquals(1L, filasEn(usuario, "Suelo"), "uno solo en el sitio Suelo");

        accion("equipar", usuario, token, atardecer);
        assertEquals("FONDO_ATARDECER", puestoEn(usuario, "Fondo"));
        assertEquals("OBJETO_ESTERA_HOJAS", puestoEn(usuario, "Suelo"), "el fondo no toca el suelo");
    }

    @Test
    void lasLucesDeInvierno_noSeCompranDespuesDelVeintiochoDeFebrero_ySiDentro() throws Exception {
        Usuario usuario = usuario();
        darPuntos(usuario, 1000);
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        int luces = productoDAO.findByCodigo("OBJETO_LUCES_INVIERNO").getProductoId();
        String base = "/api/gamificacion/productos/comprar/" + usuario.getUsuarioId() + "/";

        hoyUtc("2027-03-01T12:00:00Z");
        mockMvc.perform(post(base + luces).header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isConflict());

        hoyUtc("2027-02-28T12:00:00Z");
        mockMvc.perform(post(base + luces).header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isOk());
    }

    @Test
    void elegirIdentidadConElCore065_dejaLaAlfombraPuestaEnSuelo() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        int profundidad = productoDAO.findByCodigo("TEMA_PROFUNDIDAD").getProductoId();

        elegir(usuario, token, profundidad, "0.65.0");
        em.flush();
        em.clear();

        assertEquals(ALFOMBRA, puestoEn(usuario, "Suelo"));
        assertEquals(1L, cuantasDe(usuario, ALFOMBRA));
    }

    @Test
    void elegirIdentidadSinCabeceraOConUnCoreAnterior_noRegalaLaAlfombra() throws Exception {
        for (String core : new String[]{null, "0.63.0"}) {
            Usuario usuario = usuario();
            String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
            int profundidad = productoDAO.findByCodigo("TEMA_PROFUNDIDAD").getProductoId();

            elegir(usuario, token, profundidad, core);
            em.flush();
            em.clear();

            assertNull(puestoEn(usuario, "Suelo"), "core " + core);
            assertEquals(0L, cuantasDe(usuario, ALFOMBRA), "core " + core);
        }
    }

    private void elegir(Usuario usuario, String token, int productoId, String core) throws Exception {
        MockHttpServletRequestBuilder peticion =
                post("/api/gamificacion/identidad/elegir/" + usuario.getUsuarioId() + "/" + productoId)
                        .header("Authorization", token);
        if (core != null) peticion.header("X-Norday-Core", core);
        mockMvc.perform(peticion).andExpect(status().isOk());
    }

    private int comprar(Usuario usuario, String token, String codigo) throws Exception {
        int id = productoDAO.findByCodigo(codigo).getProductoId();
        mockMvc.perform(post("/api/gamificacion/productos/comprar/" + usuario.getUsuarioId() + "/" + id)
                        .header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isOk());
        return id;
    }

    private void accion(String que, Usuario usuario, String token, int productoId) throws Exception {
        mockMvc.perform(post("/api/gamificacion/productos/" + que + "/" + usuario.getUsuarioId() + "/" + productoId)
                        .header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isOk());
        em.flush();
        em.clear();
    }

    @SuppressWarnings("unchecked")
    private String puestoEn(Usuario usuario, String sitio) {
        List<String> r = em.createNativeQuery("SELECT p.codigo FROM usuario_equipado e "
                        + "JOIN usuario_producto up ON up.usuario_producto_id = e.usuario_producto_id "
                        + "JOIN producto p ON p.producto_id = up.producto_id "
                        + "WHERE e.usuario_id = ?1 AND e.categoria = ?2")
                .setParameter(1, usuario.getUsuarioId()).setParameter(2, sitio).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    private long filasEn(Usuario usuario, String sitio) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM usuario_equipado "
                        + "WHERE usuario_id = ?1 AND categoria = ?2")
                .setParameter(1, usuario.getUsuarioId()).setParameter(2, sitio)
                .getSingleResult()).longValue();
    }

    private long cuantasDe(Usuario usuario, String codigo) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM usuario_producto up "
                        + "JOIN producto p ON p.producto_id = up.producto_id "
                        + "WHERE up.usuario_id = ?1 AND p.codigo = ?2")
                .setParameter(1, usuario.getUsuarioId()).setParameter(2, codigo)
                .getSingleResult()).longValue();
    }

    private void darPuntos(Usuario usuario, int cantidad) {
        em.createNativeQuery("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) "
                        + "VALUES (?1, ?2, 'TEST', now())")
                .setParameter(1, usuario.getUsuarioId()).setParameter(2, cantidad).executeUpdate();
        em.flush();
    }

    private String catalogo(String token, String core) throws Exception {
        var peticion = get("/api/gamificacion/productos/catalogo")
                .header("Authorization", token).header("X-Norday-App", "habitos");
        if (core != null) peticion.header("X-Norday-Core", core);
        return mockMvc.perform(peticion).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Objetos Casa");
        u.setUsername("test-objetos-casa-" + System.nanoTime());
        u.setEmail("test-objetos-casa-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        return u;
    }
}
