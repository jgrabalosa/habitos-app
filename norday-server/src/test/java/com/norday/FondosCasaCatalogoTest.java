package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.config.CatalogoGamificacionInitializer;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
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
 * No hay fondos a la venta (T-111d, 2-dic-2026): el cielo lo pone la hora y
 * FONDO_ATARDECER y FONDO_LLUVIA se retiraron. El initializer no siembra
 * ninguno y el catálogo no sirve ninguno; las prendas puestas no se ven
 * afectadas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FondosCasaCatalogoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private IProductoDAO productoDAO;
    @Autowired private CatalogoGamificacionInitializer inicializador;

    @PersistenceContext
    private EntityManager em;

    @Test
    void elInitializerNoSiembraFondos_yLosQueHubiera_seRetiran() {
        inicializador.run();
        em.flush();
        Long activos = em.createQuery(
                        "SELECT COUNT(p) FROM Producto p WHERE p.activo = true AND "
                                + "(p.codigo LIKE 'FONDO_%' OR p.categoria = 'Fondo')", Long.class)
                .getSingleResult();
        assertEquals(0L, activos, "no hay fondos a la venta");
    }

    @Test
    void elCatalogo_noServeFondos() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        JsonNode nuevo = json.readTree(catalogo(token, "0.65.0"));
        assertTrue(StreamSupport.stream(nuevo.spliterator(), false)
                .noneMatch(n -> n.get("codigo").asText().startsWith("FONDO_")));
    }

    @Test
    void unaPrendaPuesta_sigueDespuesDeArrancar() throws Exception {
        Usuario usuario = usuario();
        String token = "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
        Producto gorro = productoDAO.findByCodigo("PRENDA_GORRO_LANA");
        Producto bufanda = productoDAO.findByCodigo("PRENDA_BUFANDA");
        em.persist(new UsuarioProducto(usuario, gorro, 1));
        em.persist(new UsuarioProducto(usuario, bufanda, 1));
        em.flush();
        accion("equipar", usuario, token, gorro.getProductoId());
        accion("equipar", usuario, token, bufanda.getProductoId());
        inicializador.run();
        em.flush();

        assertEquals("PRENDA_GORRO_LANA", puestoEn(usuario, "Cabeza"));
        assertEquals("PRENDA_BUFANDA", puestoEn(usuario, "Cuerpo"));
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
