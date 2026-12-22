package com.norday;

import com.norday.conocimiento.model.AvisoConocimiento;
import com.norday.conocimiento.repository.IAvisoConocimientoDAO;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET y PUT /api/conocimiento/aviso (T-323) por HTTP contra Postgres de verdad. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AvisoConocimientoApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private IAvisoConocimientoDAO avisoDAO;
    @PersistenceContext private EntityManager em;

    private Usuario usuario;

    @BeforeEach
    void preparar() {
        usuario = new Usuario();
        usuario.setNombre("Test aviso api");
        usuario.setUsername("test-ava-" + System.nanoTime());
        usuario.setEmail("test-ava-" + System.nanoTime() + "@example.com");
        usuario.setContrasena("contrasenaDePrueba");
        usuario.setProveedorAuth("LOCAL");
        usuario.setFechaRegistro(LocalDateTime.now());
        usuario.setIdioma("es");
        usuario.setZonaHoraria("Europe/Madrid");
        em.persist(usuario);
        em.flush();
        em.clear();
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
    }

    private ResultActions guardar(String cuerpo) throws Exception {
        return mockMvc.perform(put("/api/conocimiento/aviso").header("Authorization", token())
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions leer() throws Exception {
        return mockMvc.perform(get("/api/conocimiento/aviso").header("Authorization", token()));
    }

    @Test
    void getSinFila_devuelveLoDeSalida_ySigueSinHaberFila() throws Exception {
        leer().andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.hora").value("20:00"));

        assertNull(avisoDAO.findByUsuario(usuario.getUsuarioId()));
    }

    @Test
    void putCompleto_yGetDespues() throws Exception {
        guardar("{\"activo\": false, \"hora\": \"21:30\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.hora").value("21:30"));

        leer().andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.hora").value("21:30"));
    }

    @Test
    void putSoloConActivo_conservaLaHora_ySoloConHora_conservaElActivo() throws Exception {
        guardar("{\"activo\": false, \"hora\": \"07:05\"}").andExpect(status().isOk());

        guardar("{\"activo\": true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.hora").value("07:05"));

        guardar("{\"activo\": false, \"hora\": null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.hora").value("07:05"));
        guardar("{\"hora\": \"09:00\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.hora").value("09:00"));
    }

    @Test
    void putSinFilaConSoloLaHora_creaLaFilaConElActivoDeSalida() throws Exception {
        guardar("{\"hora\": \"06:45\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.hora").value("06:45"));

        assertEquals(LocalTime.of(6, 45), avisoDAO.findByUsuario(usuario.getUsuarioId()).getHora());
    }

    @Test
    void lasHorasMalas_son400ConPeticionInvalida() throws Exception {
        for (String mala : new String[]{"9:30", "24:00", "20:00:00", ""}) {
            guardar("{\"hora\": \"" + mala + "\"}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"))
                    .andExpect(jsonPath("$.mensaje").value("La hora del aviso no es válida: se espera HH:MM."));
        }
        assertNull(avisoDAO.findByUsuario(usuario.getUsuarioId()));
    }

    @Test
    void cuerpoVacioOMalFormado_es400() throws Exception {
        mockMvc.perform(put("/api/conocimiento/aviso").header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        guardar("{\"activo\": ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        guardar("{\"activo\": \"quizá\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
    }

    @Test
    void unPut_noCambiaElUltimoAviso() throws Exception {
        guardar("{\"activo\": true}").andExpect(status().isOk());
        AvisoConocimiento aviso = avisoDAO.findByUsuario(usuario.getUsuarioId());
        aviso.setUltimoAviso(LocalDate.of(2026, 11, 20));
        em.flush();
        em.clear();

        guardar("{\"activo\": false, \"hora\": \"22:00\"}").andExpect(status().isOk());
        em.flush();
        em.clear();

        assertEquals(LocalDate.of(2026, 11, 20), avisoDAO.findByUsuario(usuario.getUsuarioId()).getUltimoAviso());
    }

    @Test
    void sinToken_401() throws Exception {
        mockMvc.perform(get("/api/conocimiento/aviso")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/conocimiento/aviso").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
