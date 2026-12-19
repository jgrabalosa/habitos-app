package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/como-nos-conociste contra Postgres de verdad (D-132): la respuesta
 * se guarda suelta, sin ninguna columna del usuario; con token y nada más.
 * El @Transactional deshace todo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComoNosConocisteTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @PersistenceContext
    private EntityManager em;

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test ComoConocio");
        u.setUsername("test-conocio-" + System.nanoTime());
        u.setEmail("test-conocio-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        return u;
    }

    private MockHttpServletRequestBuilder peticion(Usuario u, String cuerpo, String app) {
        MockHttpServletRequestBuilder p = post("/api/como-nos-conociste")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
        if (u != null) {
            p = p.header("Authorization", "Bearer " + jwtUtil.generateToken(u.getUsuarioId(), u.getEmail()));
        }
        if (app != null) {
            p = p.header("X-Norday-App", app);
        }
        return p;
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> filas() {
        em.flush();
        return em.createNativeQuery("SELECT opcion, app FROM respuesta_como_conocio ORDER BY id").getResultList();
    }

    @Test
    void conToken_guardaLaRespuestaYLaApp_y204() throws Exception {
        Usuario u = nuevoUsuario();
        long antes = filas().size();

        mockMvc.perform(peticion(u, "{\"opcion\":\"YOUTUBE\"}", "enfoque"))
                .andExpect(status().isNoContent());

        List<Object[]> filas = filas();
        assertEquals(antes + 1, filas.size());
        Object[] ultima = filas.get(filas.size() - 1);
        assertEquals("YOUTUBE", ultima[0]);
        assertEquals("enfoque", ultima[1]);
    }

    @Test
    void laTabla_noTieneNingunaColumnaDelUsuario() {
        @SuppressWarnings("unchecked")
        List<String> columnas = em.createNativeQuery(
                        "SELECT column_name FROM information_schema.columns "
                                + "WHERE table_name = 'respuesta_como_conocio' ORDER BY column_name")
                .getResultList();
        assertEquals(List.of("app", "fecha", "id", "opcion"), columnas);
    }

    @Test
    void unaOpcionQueNoEstaEnLaLista_400_yNoGuarda() throws Exception {
        Usuario u = nuevoUsuario();
        long antes = filas().size();

        mockMvc.perform(peticion(u, "{\"opcion\":\"FACEBOOK\"}", "habitos"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(peticion(u, "{}", "habitos"))
                .andExpect(status().isBadRequest());

        assertEquals(antes, filas().size());
    }

    @Test
    void unaAppDesconocida_400() throws Exception {
        Usuario u = nuevoUsuario();

        mockMvc.perform(peticion(u, "{\"opcion\":\"INSTAGRAM\"}", "otra"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sinToken_noEntra() throws Exception {
        long antes = filas().size();

        mockMvc.perform(peticion(null, "{\"opcion\":\"INSTAGRAM\"}", "habitos"))
                .andExpect(result -> {
                    int s = result.getResponse().getStatus();
                    if (s != 401 && s != 403) {
                        throw new AssertionError("Esperaba 401 o 403 y fue " + s);
                    }
                });

        assertEquals(antes, filas().size());
    }
}
