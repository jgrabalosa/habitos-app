package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.service.MascotaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El nombre de la mascota: 12 caracteres como máximo, los que se ven (un
 * emoji, también el compuesto, cuenta 1); más largo, 400 y el nombre guardado
 * no cambia. Se guarda sin los espacios de los extremos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MascotaNombreLimiteTest {

    private static final String EMOJI_COMPUESTO = "👩‍💻"; // 👩‍💻

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private MascotaService mascotaService;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private String token;

    @BeforeEach
    void unUsuario() {
        String email = "test-mnl-" + System.nanoTime() + "@example.com";
        usuario = new Usuario();
        usuario.setNombre("Test Nombre Mascota");
        usuario.setUsername("test-mnl-" + System.nanoTime());
        usuario.setEmail(email);
        usuario.setContrasena("contrasenaDePrueba");
        usuario.setProveedorAuth("LOCAL");
        usuario.setFechaRegistro(LocalDateTime.now());
        usuario.setIdioma("es");
        usuario.setZonaHoraria("Europe/Madrid");
        em.persist(usuario);
        em.flush();
        token = jwtUtil.generateToken(usuario.getUsuarioId(), email);
    }

    private ResultActions ponerNombre(String nombre) throws Exception {
        String json = "{\"nombre\":\"" + nombre + "\"}";
        return mockMvc.perform(put("/api/mascota/" + usuario.getUsuarioId() + "/nombre")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private String nombreGuardado() {
        em.flush();
        em.clear();
        return mascotaService.obtenerOCrear(usuario.getUsuarioId()).getNombre();
    }

    @Test
    void doceCaracteres_seGuarda() throws Exception {
        ponerNombre("123456789012").andExpect(status().isOk());
        assertEquals("123456789012", nombreGuardado());
    }

    @Test
    void treceCaracteres_da400YNoCambiaElNombre() throws Exception {
        ponerNombre("Nori").andExpect(status().isOk());
        ponerNombre("1234567890123").andExpect(status().isBadRequest());
        assertEquals("Nori", nombreGuardado());
    }

    @Test
    void losEspaciosDeLosExtremos_noSeGuardan() throws Exception {
        ponerNombre("  Nori  ").andExpect(status().isOk());
        assertEquals("Nori", nombreGuardado());
    }

    @Test
    void emojiCompuestoMasOnceLetras_sonDoce_seGuarda() throws Exception {
        String nombre = EMOJI_COMPUESTO + "abcdefghijk";
        ponerNombre(nombre).andExpect(status().isOk());
        assertEquals(nombre, nombreGuardado());
    }

    @Test
    void emojiCompuestoMasDoceLetras_sonTrece_da400() throws Exception {
        ponerNombre("Nori").andExpect(status().isOk());
        ponerNombre(EMOJI_COMPUESTO + "abcdefghijkl").andExpect(status().isBadRequest());
        assertEquals("Nori", nombreGuardado());
    }
}
