package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-087: {@code GET /api/gamificacion/logros/catalogo?todos=true} devuelve el
 * catálogo entero de logros activos, de cualquier app, con {@code origenApp}
 * en cada logro. Sin el parámetro, lo de siempre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LogrosComunesCatalogoTest {

    /** Logro de Norday Habits (origenApp = habitos), visto desde Norday Focus. */
    private static final String DE_HABITOS = "RACHA_3";
    /** Logro genérico del motor (origenApp = null). */
    private static final String GENERICO = "MASCOTA_CRIA";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;

    @PersistenceContext
    private EntityManager em;

    @Test
    void conTodosTrue_laAppEnfoque_veTambienLosLogrosDeHabitos() throws Exception {
        JsonNode catalogo = catalogo("enfoque", "?todos=true");

        assertTrue(enCatalogo(catalogo, DE_HABITOS), "debe traer " + DE_HABITOS);
        assertTrue(enCatalogo(catalogo, "ENFOQUE_PRIMERA_SESION"));
    }

    @Test
    void sinTodos_laAppEnfoque_noVeLosLogrosDeHabitos() throws Exception {
        JsonNode catalogo = catalogo("enfoque", "");

        assertFalse(enCatalogo(catalogo, DE_HABITOS), "sin ?todos no debe traer " + DE_HABITOS);
        assertTrue(enCatalogo(catalogo, "ENFOQUE_PRIMERA_SESION"));
    }

    @Test
    void cadaLogroLlevaOrigenAppEnElJson() throws Exception {
        JsonNode catalogo = catalogo("enfoque", "?todos=true");

        assertEquals("habitos", campo(catalogo, DE_HABITOS, "origenApp"));
        assertEquals("enfoque", campo(catalogo, "ENFOQUE_PRIMERA_SESION", "origenApp"));
        JsonNode generico = nodo(catalogo, GENERICO);
        assertNotNull(generico, "el genérico debe estar en el catálogo");
        assertTrue(generico.has("origenApp"), "el campo origenApp debe existir aunque sea null");
        assertTrue(generico.get("origenApp").isNull());
    }

    private JsonNode catalogo(String appId, String query) throws Exception {
        String respuesta = mockMvc.perform(get("/api/gamificacion/logros/catalogo" + query)
                        .header("X-Norday-App", appId)
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(usuario().getUsuarioId(), "logros-comunes@example.com")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta);
    }

    private static JsonNode nodo(JsonNode catalogo, String codigo) {
        for (JsonNode logro : catalogo) {
            if (codigo.equals(logro.path("codigo").asText())) return logro;
        }
        return null;
    }

    private static boolean enCatalogo(JsonNode catalogo, String codigo) {
        return nodo(catalogo, codigo) != null;
    }

    private static String campo(JsonNode catalogo, String codigo, String campo) {
        JsonNode logro = nodo(catalogo, codigo);
        assertNotNull(logro, "no está en el catálogo: " + codigo);
        return logro.path(campo).asText();
    }

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Logros Comunes");
        u.setUsername("test-logros-comunes-" + System.nanoTime());
        u.setEmail("test-logros-comunes-" + System.nanoTime() + "@example.com");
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
