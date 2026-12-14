package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.config.CatalogoGamificacionInitializer;
import com.norday.gamificacion.model.Producto;
import com.norday.habitos.config.ProductosHabitosInitializer;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fecha de alta del producto (T-106): la pone sola el @PrePersist (UTC), lo que
 * ya existía se queda en NULL aunque corran los initializers, la V36 tal cual
 * está en el fichero no falla si la columna ya existe, y el catálogo por HTTP
 * la devuelve (o null).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FechaAltaProductoTest {

    private static final String VIEJO = "COMIDA_BASICA";

    @PersistenceContext private EntityManager em;
    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private CatalogoGamificacionInitializer catalogoInitializer;
    @Autowired private ProductosHabitosInitializer habitosInitializer;

    private Usuario titular() {
        Usuario u = new Usuario();
        u.setNombre("Titular");
        u.setUsername("titular-" + System.nanoTime());
        u.setEmail("titular-" + System.nanoTime() + "@norday.local");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        return u;
    }

    private Producto nuevo() {
        Producto p = new Producto("TEST_ALTA_" + System.nanoTime(), "Producto de prueba", "Para el test",
                "Cabeza", "EQUIPABLE", 100, null);
        em.persist(p);
        em.flush();
        em.clear();
        return p;
    }

    private Object fechaAltaEnBase(String codigo) {
        return em.createNativeQuery("SELECT fecha_alta FROM producto WHERE codigo = :c")
                .setParameter("c", codigo).getSingleResult();
    }

    private void dejarViejo() {
        em.createNativeQuery("UPDATE producto SET fecha_alta = NULL WHERE codigo = :c")
                .setParameter("c", VIEJO).executeUpdate();
        em.clear();
    }

    @Test
    void unProductoNuevo_leidoOtraVezDeLaBase_tieneLaFechaDeHoyEnUtc() {
        Producto p = nuevo();

        Object fecha = fechaAltaEnBase(p.getCodigo());

        assertNotNull(fecha, "el @PrePersist la pone sola");
        assertEquals(LocalDate.now(ZoneOffset.UTC), ((Date) fecha).toLocalDate());
    }

    @Test
    void unProductoViejoConFechaNull_siguiendoNull_trasVolverACorrerLosInitializers() {
        dejarViejo();
        assertNull(fechaAltaEnBase(VIEJO));

        catalogoInitializer.run();
        habitosInitializer.run();
        em.flush();
        em.clear();

        assertNull(fechaAltaEnBase(VIEJO));
    }

    @Test
    void laV36_ejecutadaTalCual_noFallaAunqueLaColumnaYaExista() throws Exception {
        String sql = new ClassPathResource("db/migration/V36__fecha_alta_producto.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        String sentencia = sql.replaceAll("(?m)^--.*$", "").trim();
        assertTrue(sentencia.endsWith(";"));
        sentencia = sentencia.substring(0, sentencia.length() - 1);
        assertFalse(sentencia.contains(";"), "una sola sentencia");

        Producto p = nuevo();
        em.createNativeQuery(sentencia).executeUpdate();
        em.createNativeQuery(sentencia).executeUpdate();
        em.clear();

        assertNotNull(fechaAltaEnBase(p.getCodigo()), "no toca lo que ya había");
    }

    @Test
    void elCatalogoPorHttp_traeFechaAltaEnElNuevo_ynullEnElViejo() throws Exception {
        Producto p = nuevo();
        dejarViejo();

        // Un usuario de verdad: desde T-121a el filtro JWT anota el uso de la
        // app en usuario_app, con clave ajena a usuario. Con un id que no
        // existe, el fallo de esa escritura deja abortada la transacción del
        // test y la consulta del catálogo da 400.
        Usuario u = titular();
        String token = "Bearer " + jwtUtil.generateToken(u.getUsuarioId(), u.getEmail());
        String cuerpo = mockMvc.perform(get("/api/gamificacion/productos/catalogo")
                        .header("Authorization", token)
                        .header("X-Norday-App", "habitos"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode catalogo = json.readTree(cuerpo);

        JsonNode delNuevo = StreamSupport.stream(catalogo.spliterator(), false)
                .filter(n -> p.getCodigo().equals(n.get("codigo").asText())).findFirst().orElse(null);
        JsonNode delViejo = StreamSupport.stream(catalogo.spliterator(), false)
                .filter(n -> VIEJO.equals(n.get("codigo").asText())).findFirst().orElse(null);

        assertNotNull(delNuevo);
        assertNotNull(delViejo);
        assertEquals(LocalDate.now(ZoneOffset.UTC).toString(), delNuevo.get("fechaAlta").asText());
        assertTrue(delViejo.has("fechaAlta"));
        assertTrue(delViejo.get("fechaAlta").isNull());
    }
}
