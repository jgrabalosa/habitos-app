package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.config.CatalogoGamificacionInitializer;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
import com.norday.gamificacion.model.dto.OfertaDTO;
import com.norday.gamificacion.repository.IOfertaDAO;
import com.norday.gamificacion.repository.IProductoDAO;
import com.norday.gamificacion.service.RelojTienda;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las seis comidas de Nori (T-078): las cinco nuevas que siembra el
 * initializer (con su precio, categoría, versión mínima del core y, las dos de
 * temporada, su oferta), el renombrado de COMIDA_BASICA (V37) y el tope de 3
 * comidas al día entre todas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComidasCatalogoTest {

    /** codigo → {precio, coleccion o null, hasta o null}. */
    private static final Map<String, Object[]> NUEVAS = new LinkedHashMap<>();
    static {
        NUEVAS.put("COMIDA_AGUA_FRESCA", new Object[]{50, null, null});
        NUEVAS.put("COMIDA_CHOCOLATE", new Object[]{150, "INVIERNO_2026", LocalDate.of(2027, 2, 28)});
        NUEVAS.put("COMIDA_TURRON", new Object[]{150, "NAVIDAD_2026", LocalDate.of(2027, 1, 7)});
        NUEVAS.put("COMIDA_AGUA_GAS", new Object[]{200, null, null});
        NUEVAS.put("COMIDA_MIEL", new Object[]{250, null, null});
    }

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

    private void hoyUtc(String instante) {
        doReturn(Instant.parse(instante)).when(reloj).ahora();
    }

    @Test
    void lasCincoNuevas_seCreanUnaVez_conPrecioCategoriaVersionYOfertaSoloLasDeTemporada() {
        inicializador.run();
        inicializador.run();
        em.flush();
        NUEVAS.forEach((codigo, e) -> {
            Long filas = em.createQuery("SELECT COUNT(p) FROM Producto p WHERE p.codigo = :c", Long.class)
                    .setParameter("c", codigo).getSingleResult();
            assertEquals(1L, filas, codigo);
            Producto p = productoDAO.findByCodigo(codigo);
            assertTrue(p.isActivo(), codigo);
            assertNull(p.getOrigenApp(), codigo);
            assertEquals("CONSUMIBLE", p.getTipo(), codigo);
            assertEquals("Consumible", p.getCategoria(), codigo);
            assertEquals((int) (Integer) e[0], p.getPrecio(), codigo);
            assertEquals(e[1], p.getColeccion(), codigo);
            assertEquals("0.65.0", p.getVersionMinimaCore(), codigo);
            assertFalse(p.getDescripcion().isBlank(), codigo);

            List<OfertaDTO> ofertas = ofertaDAO.deProducto(p.getProductoId());
            if (e[2] == null) {
                assertTrue(ofertas.isEmpty(), codigo + " se vende siempre");
            } else {
                assertEquals(1, ofertas.size(), codigo);
                assertEquals(e[2], ofertas.get(0).hasta(), codigo);
                assertEquals((Integer) e[0], ofertas.get(0).precio(), codigo);
            }
        });
    }

    @Test
    void conElCore065_salenEnElCatalogo_yConUnoAnterior_no() throws Exception {
        hoyUtc("2026-12-10T12:00:00Z");
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());

        JsonNode nuevo = catalogo(token, "0.65.0");
        for (String codigo : NUEVAS.keySet()) {
            assertTrue(StreamSupport.stream(nuevo.spliterator(), false)
                    .anyMatch(n -> codigo.equals(n.get("codigo").asText())), codigo + " con 0.65.0");
        }
        for (String viejo : new String[]{"0.63.0", null}) {
            String cuerpo = catalogoTexto(token, viejo);
            for (String codigo : NUEVAS.keySet()) {
                assertFalse(cuerpo.contains(codigo), codigo + " con el core " + viejo);
            }
            assertTrue(cuerpo.contains("COMIDA_BASICA"), "la de siempre sí");
        }
    }

    @Test
    void chocolateYTurron_noSeCompranDespuesDeSuFecha_ySiDentro() throws Exception {
        Usuario usuario = usuario();
        em.createNativeQuery("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) "
                        + "VALUES (?1, 1000, 'TEST', now())")
                .setParameter(1, usuario.getUsuarioId()).executeUpdate();
        em.flush();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        String base = "/api/gamificacion/productos/comprar/" + usuario.getUsuarioId() + "/";
        int chocolate = productoDAO.findByCodigo("COMIDA_CHOCOLATE").getProductoId();
        int turron = productoDAO.findByCodigo("COMIDA_TURRON").getProductoId();

        hoyUtc("2027-03-01T12:00:00Z");
        mockMvc.perform(post(base + chocolate).header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isConflict());
        hoyUtc("2027-01-08T12:00:00Z");
        mockMvc.perform(post(base + turron).header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isConflict());
        // El chocolate sigue en venta hasta el 28-feb; el turrón, hasta el 7-ene.
        mockMvc.perform(post(base + chocolate).header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isOk());
        hoyUtc("2027-01-07T12:00:00Z");
        mockMvc.perform(post(base + turron).header("Authorization", token).header("X-Norday-Core", "0.65.0"))
                .andExpect(status().isOk());
    }

    @Test
    void unaDeCadaDa15Xp_yLaCuartaDelDiaEsElLleno_seaLaQueSea() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        List<String> codigos = new java.util.ArrayList<>(NUEVAS.keySet());
        codigos.add("COMIDA_BASICA");
        for (String codigo : codigos) {
            Producto p = productoDAO.findByCodigo(codigo);
            em.persist(new UsuarioProducto(usuario, p, 1));
        }
        em.flush();

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/gamificacion/productos/usar/" + usuario.getUsuarioId() + "/"
                            + productoDAO.findByCodigo(codigos.get(i)).getProductoId())
                            .header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.xpGanada").value(15));
        }
        for (int i = 3; i < codigos.size(); i++) {
            mockMvc.perform(post("/api/gamificacion/productos/usar/" + usuario.getUsuarioId() + "/"
                            + productoDAO.findByCodigo(codigos.get(i)).getProductoId())
                            .header("Authorization", token))
                    .andExpect(status().isConflict());
        }
    }

    /**
     * La V37 ejecutada tal cual está en el fichero: renombra COMIDA_BASICA y no
     * toca ninguna otra fila. Es un UPDATE, sin DDL; el @Transactional lo deshace.
     */
    @Test
    void laV37_renombraLaComidaBasica_yNoTocaNingunaOtraFila() throws Exception {
        em.createNativeQuery("UPDATE producto SET nombre = 'Comida', descripcion = 'Alimenta a tu mascota "
                + "y gana experiencia' WHERE codigo = 'COMIDA_BASICA'").executeUpdate();
        em.flush();
        Object[] otraAntes = fila("COMIDA_MIEL");
        String restoAntes = resto();

        String sql = new ClassPathResource("db/migration/V37__bayas_del_bosque.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
        assertEquals(1, sentencias.size());
        int tocadas = em.createNativeQuery(sentencias.get(0)).executeUpdate();

        assertEquals(1, tocadas, "solo la fila de COMIDA_BASICA");
        em.flush();
        em.clear();
        Object[] basica = fila("COMIDA_BASICA");
        assertEquals("Bayas del bosque", basica[0]);
        assertEquals("Bayas del bosque para Nori: alimentan y dan experiencia", basica[1]);
        assertEquals(100, ((Number) basica[2]).intValue(), "el precio no cambia");
        assertArrayEquals(otraAntes, fila("COMIDA_MIEL"));
        assertEquals(restoAntes, resto(), "ninguna otra fila cambia");
    }

    /** Todas las filas menos COMIDA_BASICA, en un solo texto comparable. */
    @SuppressWarnings("unchecked")
    private String resto() {
        List<Object[]> filas = em.createNativeQuery("SELECT codigo, nombre, descripcion, precio "
                + "FROM producto WHERE codigo <> 'COMIDA_BASICA' ORDER BY codigo").getResultList();
        return filas.stream().map(Arrays::toString).collect(java.util.stream.Collectors.joining("\n"));
    }

    private Object[] fila(String codigo) {
        return (Object[]) em.createNativeQuery("SELECT nombre, descripcion, precio FROM producto WHERE codigo = ?1")
                .setParameter(1, codigo).getSingleResult();
    }

    private JsonNode catalogo(String token, String core) throws Exception {
        return json.readTree(catalogoTexto(token, core));
    }

    private String catalogoTexto(String token, String core) throws Exception {
        var peticion = get("/api/gamificacion/productos/catalogo")
                .header("Authorization", token).header("X-Norday-App", "habitos");
        if (core != null) peticion.header("X-Norday-Core", core);
        return mockMvc.perform(peticion).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Comidas Catalogo");
        u.setUsername("test-comidas-cat-" + System.nanoTime());
        u.setEmail("test-comidas-cat-" + System.nanoTime() + "@example.com");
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
