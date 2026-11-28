package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.config.CatalogoGamificacionInitializer;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
import com.norday.gamificacion.repository.IOfertaDAO;
import com.norday.gamificacion.repository.IProductoDAO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Los dos fondos de la casa de Nori (T-067a): Atardecer y Lluvia. Los siembra
 * el initializer, EQUIPABLE, categoría "Fondo", colección "CASA", a 1000
 * puntos, sin oferta y solo para el core 0.65.0 o más. Noche es lo de serie
 * y no es un producto.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FondosCasaCatalogoTest {

    private static final List<String> FONDOS = List.of("FONDO_ATARDECER", "FONDO_LLUVIA");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private IProductoDAO productoDAO;
    @Autowired private IOfertaDAO ofertaDAO;
    @Autowired private CatalogoGamificacionInitializer inicializador;

    @PersistenceContext
    private EntityManager em;

    @Test
    void seCreanUnaVez_conSusDatos_ySinOfertas() {
        inicializador.run();
        inicializador.run();
        em.flush();
        for (String codigo : FONDOS) {
            Long filas = em.createQuery("SELECT COUNT(p) FROM Producto p WHERE p.codigo = :c", Long.class)
                    .setParameter("c", codigo).getSingleResult();
            assertEquals(1L, filas, codigo);
            Producto p = productoDAO.findByCodigo(codigo);
            assertTrue(p.isActivo(), codigo + " no se retira: está en el catálogo del motor");
            assertNull(p.getOrigenApp(), codigo);
            assertEquals("EQUIPABLE", p.getTipo(), codigo);
            assertEquals("Fondo", p.getCategoria(), codigo);
            assertEquals("CASA", p.getColeccion(), codigo);
            assertEquals(1000, p.getPrecio(), codigo);
            assertEquals("0.65.0", p.getVersionMinimaCore(), codigo);
            assertFalse(p.getDescripcion().isBlank(), codigo);
            assertTrue(ofertaDAO.deProducto(p.getProductoId()).isEmpty(), codigo + " se vende siempre");
        }
    }

    @Test
    void unCoreAnterior_noLosVe_yConElCore065_si() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());

        JsonNode nuevo = json.readTree(catalogo(token, "0.65.0"));
        for (String codigo : FONDOS) {
            assertTrue(StreamSupport.stream(nuevo.spliterator(), false)
                    .anyMatch(n -> codigo.equals(n.get("codigo").asText())), codigo + " con 0.65.0");
        }
        for (String viejo : new String[]{"0.63.0", null}) {
            String cuerpo = catalogo(token, viejo);
            for (String codigo : FONDOS) {
                assertFalse(cuerpo.contains(codigo), codigo + " con el core " + viejo);
            }
        }
    }

    @Test
    void comprarYEquipar_dejaUnoPuesto_equiparElOtroLoSustituye_yDesequiparVaciaElSitio() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        darPuntos(usuario, 3000);
        int atardecer = comprar(usuario, token, "FONDO_ATARDECER");
        int lluvia = comprar(usuario, token, "FONDO_LLUVIA");
        assertNull(fondoPuesto(usuario), "comprar no pone");

        accion("equipar", usuario, token, atardecer);
        assertEquals("FONDO_ATARDECER", fondoPuesto(usuario));
        accion("equipar", usuario, token, lluvia);
        assertEquals("FONDO_LLUVIA", fondoPuesto(usuario));
        assertEquals(1L, filasEnFondo(usuario), "uno solo en el sitio Fondo");

        accion("desequipar", usuario, token, lluvia);
        assertNull(fondoPuesto(usuario));
        assertEquals(0L, filasEnFondo(usuario));
    }

    @Test
    void unaPrendaPuesta_sigueDespuesDePonerUnFondo() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        darPuntos(usuario, 1000);
        Producto gorro = productoDAO.findByCodigo("PRENDA_GORRO_LANA");
        Producto bufanda = productoDAO.findByCodigo("PRENDA_BUFANDA");
        em.persist(new UsuarioProducto(usuario, gorro, 1));
        em.persist(new UsuarioProducto(usuario, bufanda, 1));
        em.flush();
        accion("equipar", usuario, token, gorro.getProductoId());
        accion("equipar", usuario, token, bufanda.getProductoId());

        int fondo = comprar(usuario, token, "FONDO_LLUVIA");
        accion("equipar", usuario, token, fondo);

        assertEquals("FONDO_LLUVIA", fondoPuesto(usuario));
        assertEquals("PRENDA_GORRO_LANA", puestoEn(usuario, "Cabeza"));
        assertEquals("PRENDA_BUFANDA", puestoEn(usuario, "Cuerpo"));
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

    private String fondoPuesto(Usuario usuario) {
        return puestoEn(usuario, "Fondo");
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

    private long filasEnFondo(Usuario usuario) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM usuario_equipado "
                        + "WHERE usuario_id = ?1 AND categoria = 'Fondo'")
                .setParameter(1, usuario.getUsuarioId()).getSingleResult()).longValue();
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
        u.setNombre("Test Fondos Casa");
        u.setUsername("test-fondos-casa-" + System.nanoTime());
        u.setEmail("test-fondos-casa-" + System.nanoTime() + "@example.com");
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
