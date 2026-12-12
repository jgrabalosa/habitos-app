package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.service.CorreoBienvenidaService;
import com.norday.core.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Convertir un invitado en cuenta de verdad (T-107b): la misma fila, sin mover
 * datos. Cada test usa su IP en X-Forwarded-For por el RateLimitFilter.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ConvertirInvitadoTest {

    private static final String SECRETO = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP_-0123456789".substring(0, 43);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private UsuarioService usuarioService;

    @PersistenceContext
    private EntityManager em;

    @MockitoBean
    private CorreoBienvenidaService correoBienvenida;

    private JsonNode cuerpo(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode crearInvitado(String ip) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/usuarios/invitado")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secreto\":\"" + SECRETO + "\"}"))
                .andReturn();
        assertEquals(201, r.getResponse().getStatus());
        return cuerpo(r);
    }

    private MvcResult convertir(String ip, JsonNode sesion, int idUrl, String cuerpoJson) throws Exception {
        return mockMvc.perform(post("/api/usuarios/" + idUrl + "/convertir")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + sesion.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoJson))
                .andReturn();
    }

    private MvcResult convertir(String ip, JsonNode sesion, String email, String contrasena) throws Exception {
        return convertir(ip, sesion, sesion.get("usuarioId").asInt(),
                "{\"nombre\":\"Ana\",\"email\":\"" + email + "\",\"contrasena\":\"" + contrasena + "\"}");
    }

    private Object[] fila(int id) {
        em.flush();
        em.clear();
        return (Object[]) em.createNativeQuery(
                        "SELECT email, proveedor_auth, secreto_invitado, fecha_registro, nombre, username "
                                + "FROM usuario WHERE usuario_id = :id")
                .setParameter("id", id).getSingleResult();
    }

    private void crearUsuarioLocal(String email) {
        em.createNativeQuery("INSERT INTO usuario (nombre, username, email, contrasena, proveedor_auth, fecha_registro) "
                        + "VALUES ('Otro', :u, :e, 'x-no-es-un-hash', 'LOCAL', now())")
                .setParameter("u", "otro_" + System.nanoTime())
                .setParameter("e", email)
                .executeUpdate();
    }

    private long contar(String sql, int id) {
        return ((Number) em.createNativeQuery(sql).setParameter("id", id).getSingleResult()).longValue();
    }

    @Test
    void convertir_conservaLaFilaYLosDatos_yCambiaLaCuenta() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.1");
        int id = sesion.get("usuarioId").asInt();
        em.flush();
        em.createNativeQuery("INSERT INTO habito (nombre, frecuencia, meta, fecha_inicio, fecha_creacion, "
                        + "recordatorio_activo, activo, propietario_id) "
                        + "VALUES ('Leer', 'DIARIO', 1, current_date, now(), true, true, :id)")
                .setParameter("id", id).executeUpdate();
        em.createNativeQuery("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) "
                        + "VALUES (:id, 7, 'PRUEBA', now())")
                .setParameter("id", id).executeUpdate();
        Object[] antes = fila(id);

        MvcResult r = convertir("10.108.0.1", sesion, "ana-conv@example.com", "secreta");
        assertEquals(200, r.getResponse().getStatus());
        JsonNode nueva = cuerpo(r);
        assertEquals(id, nueva.get("usuarioId").asInt());
        assertEquals("LOCAL", nueva.get("proveedorAuth").asText());
        assertEquals("ana-conv@example.com", nueva.get("email").asText());

        Object[] despues = fila(id);
        assertEquals("ana-conv@example.com", despues[0]);
        assertEquals("LOCAL", despues[1]);
        assertNull(despues[2]);
        assertEquals(antes[3], despues[3], "fecha_registro no cambia");
        assertEquals("Ana", despues[4]);
        assertTrue(((String) despues[5]).matches("ana-conv_\\d{4}"));
        assertEquals(1, contar("SELECT count(*) FROM habito WHERE propietario_id = :id", id));
        assertEquals(7, contar("SELECT coalesce(sum(cantidad),0) FROM usuario_moneda WHERE usuario_id = :id", id));

        // El login con el correo y la contraseña nuevos funciona.
        MvcResult login = mockMvc.perform(post("/api/usuarios/login")
                        .header("X-Forwarded-For", "10.108.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana-conv@example.com\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, login.getResponse().getStatus());
        assertEquals(id, cuerpo(login).get("usuarioId").asInt());
    }

    @Test
    void convertir_daTokenQueSirve_yElSecretoDeAntesYaNoEntra() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.2");
        int id = sesion.get("usuarioId").asInt();
        JsonNode nueva = cuerpo(convertir("10.108.0.2", sesion, "tok-conv@example.com", "secreta"));
        assertNotEquals(sesion.get("token").asText(), nueva.get("token").asText());
        mockMvc.perform(get("/api/usuarios/" + id)
                        .header("Authorization", "Bearer " + nueva.get("token").asText()))
                .andExpect(status().isOk());

        MvcResult entrar = mockMvc.perform(post("/api/usuarios/invitado/entrar")
                        .header("X-Forwarded-For", "10.108.0.2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioId\":" + id + ",\"secreto\":\"" + SECRETO + "\"}"))
                .andReturn();
        assertEquals(401, entrar.getResponse().getStatus());
    }

    @Test
    void convertir_conCorreoDeOtroUsuario_da409YElInvitadoSigueIgual() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.3");
        int id = sesion.get("usuarioId").asInt();
        crearUsuarioLocal("ocupado-conv@example.com");
        Object[] antes = fila(id);

        MvcResult r = convertir("10.108.0.3", sesion, "ocupado-conv@example.com", "secreta");
        assertEquals(409, r.getResponse().getStatus());
        assertTrue(r.getResponse().getContentAsString().contains("Ya existe un usuario con ese email"));

        Object[] despues = fila(id);
        assertEquals(antes[0], despues[0]);
        assertEquals("INVITADO", despues[1]);
        assertEquals(antes[2], despues[2]);
        assertNotNull(despues[2]);
    }

    @Test
    void convertir_unaCuentaLocal_da409() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.4");
        convertir("10.108.0.4", sesion, "primera-conv@example.com", "secreta");
        MvcResult r = convertir("10.108.0.4", sesion, "segunda-conv@example.com", "secreta");
        assertEquals(409, r.getResponse().getStatus());
        assertTrue(r.getResponse().getContentAsString().contains("Esta cuenta ya está registrada"));
    }

    @Test
    void convertir_laCuentaDeOtro_da403() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.5");
        int otro = sesion.get("usuarioId").asInt() + 1;
        MvcResult r = convertir("10.108.0.5", sesion, otro,
                "{\"email\":\"ajeno-conv@example.com\",\"contrasena\":\"secreta\"}");
        assertEquals(403, r.getResponse().getStatus());
    }

    @Test
    void convertir_conDatosMalos_da400YNoCambiaNada() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.6");
        int id = sesion.get("usuarioId").asInt();
        Object[] antes = fila(id);

        assertEquals(400, convertir("10.108.0.6", sesion, "no-es-correo", "secreta").getResponse().getStatus());
        assertEquals(400, convertir("10.108.0.6", sesion, "corta-conv@example.com", "12345").getResponse().getStatus());
        String largo = "a".repeat(145) + "@example.com";
        assertEquals(400, convertir("10.108.0.6", sesion, largo, "secreta").getResponse().getStatus());
        assertEquals(400, convertir("10.108.0.6", sesion, id,
                "{\"nombre\":\"A\",\"email\":\"n-conv@example.com\",\"contrasena\":\"secreta\"}")
                .getResponse().getStatus());

        Object[] despues = fila(id);
        assertEquals(antes[0], despues[0]);
        assertEquals("INVITADO", despues[1]);
    }

    @Test
    void convertir_mandaElCorreoDeBienvenida_deHabitsSinCabecera() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.7");
        convertir("10.108.0.7", sesion, "bienvenida-conv@example.com", "secreta");
        verify(correoBienvenida).enviar(any(), eq("habitos"));
    }

    @Test
    void convertir_desdeFocus_mandaElCorreoDeFocus_yConUnaCabeceraRaraElDeHabits() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.17");
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + sesion.get("usuarioId").asInt() + "/convertir")
                        .header("X-Forwarded-For", "10.108.0.17")
                        .header("X-Norday-App", "enfoque")
                        .header("Authorization", "Bearer " + sesion.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"email\":\"focus-conv@example.com\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus());
        verify(correoBienvenida).enviar(any(), eq("enfoque"));

        // Una cabecera que no se conoce no rechaza el alta: el correo de Habits.
        JsonNode otra = crearInvitado("10.108.0.18");
        MvcResult r2 = mockMvc.perform(post("/api/usuarios/" + otra.get("usuarioId").asInt() + "/convertir")
                        .header("X-Forwarded-For", "10.108.0.18")
                        .header("X-Norday-App", "otra-app")
                        .header("Authorization", "Bearer " + otra.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"email\":\"rara-conv@example.com\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r2.getResponse().getStatus());
        verify(correoBienvenida).enviar(any(), eq("habitos"));
    }

    @Test
    void convertirConGoogle_mismaFila_proveedorGoogle_yElLogroConcedido() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.8");
        int id = sesion.get("usuarioId").asInt();
        Object[] antes = fila(id);

        usuarioService.convertirInvitadoConGoogle(id, "goo-conv@example.com", "Gabi Google");

        Object[] despues = fila(id);
        assertEquals("goo-conv@example.com", despues[0]);
        assertEquals("GOOGLE", despues[1]);
        assertNull(despues[2]);
        assertEquals(antes[3], despues[3]);
        assertEquals("Gabi Google", despues[4]);
        assertEquals(1, contar("SELECT count(*) FROM usuario_logro ul JOIN logro l ON l.logro_id = ul.logro_id "
                + "WHERE ul.usuario_id = :id AND l.codigo = 'LOGIN_GOOGLE'", id));
        verify(correoBienvenida).enviar(any(), eq("habitos"));
    }

    @Test
    void convertirGoogle_conUnTokenQueNoEsDeGoogle_da400YElInvitadoSigueIgual() throws Exception {
        JsonNode sesion = crearInvitado("10.108.0.9");
        int id = sesion.get("usuarioId").asInt();
        Object[] antes = fila(id);

        MvcResult r = mockMvc.perform(post("/api/usuarios/" + id + "/convertir-google")
                        .header("X-Forwarded-For", "10.108.0.9")
                        .header("Authorization", "Bearer " + sesion.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"esto-no-es-un-token\"}"))
                .andReturn();
        assertEquals(400, r.getResponse().getStatus());
        assertTrue(r.getResponse().getContentAsString().contains("Token de Google inválido"));

        Object[] despues = fila(id);
        assertEquals(antes[0], despues[0]);
        assertEquals("INVITADO", despues[1]);
        assertEquals(antes[2], despues[2]);
    }
}
