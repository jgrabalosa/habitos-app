package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.service.CorreoBienvenidaService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cuenta de invitado (T-107a) por HTTP contra la cadena de verdad. Cada test
 * usa su propia IP en X-Forwarded-For: el limitador es de 10 por minuto y por
 * IP, y en MockMvc todas las peticiones salen de la misma.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CuentaInvitadoTest {

    private static final String SECRETO = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP_-0123456789".substring(0, 43);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper json;

    @PersistenceContext
    private EntityManager em;

    @MockitoBean
    private CorreoBienvenidaService correoBienvenida;

    private MvcResult crear(String ip, String secreto) throws Exception {
        return mockMvc.perform(post("/api/usuarios/invitado")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secreto\":\"" + secreto + "\"}"))
                .andReturn();
    }

    private MvcResult entrar(String ip, Object usuarioId, String secreto) throws Exception {
        return mockMvc.perform(post("/api/usuarios/invitado/entrar")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioId\":" + usuarioId + ",\"secreto\":\"" + secreto + "\"}"))
                .andReturn();
    }

    private JsonNode cuerpo(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private void tokenSirve(JsonNode sesion) throws Exception {
        mockMvc.perform(get("/api/usuarios/" + sesion.get("usuarioId").asInt())
                        .header("Authorization", "Bearer " + sesion.get("token").asText()))
                .andExpect(status().isOk());
    }

    private long contarUsuarios() {
        return ((Number) em.createNativeQuery("SELECT count(*) FROM usuario").getSingleResult()).longValue();
    }

    @Test
    void crearInvitado_devuelve201ConSesionYTokenQueSirve() throws Exception {
        MvcResult r = crear("10.107.0.1", SECRETO);
        assertEquals(201, r.getResponse().getStatus());
        JsonNode s = cuerpo(r);
        assertEquals("INVITADO", s.get("proveedorAuth").asText());
        assertTrue(s.get("esNuevo").asBoolean());
        tokenSirve(s);
    }

    @Test
    void crearInvitado_guardaLosValoresDeRellenoYElSecretoConHash() throws Exception {
        JsonNode s = cuerpo(crear("10.107.0.2", SECRETO));
        int id = s.get("usuarioId").asInt();
        em.flush();
        em.clear();
        Object[] fila = (Object[]) em.createNativeQuery(
                        "SELECT email, nombre, username, secreto_invitado, proveedor_auth FROM usuario WHERE usuario_id = :id")
                .setParameter("id", id).getSingleResult();
        assertTrue(((String) fila[0]).matches("invitado-[0-9a-f]{32}@norday\\.invalid"));
        assertEquals("Invitado", fila[1]);
        assertTrue(((String) fila[2]).matches("invitado_[0-9a-f]{8}"));
        assertNotNull(fila[3]);
        assertNotEquals(SECRETO, fila[3]);
        assertTrue(((String) fila[3]).startsWith("$2"), "hash BCrypt");
        assertEquals("INVITADO", fila[4]);
    }

    @Test
    void entrar_conElSecretoBueno_da200YTokenQueSirve_sinEsNuevo() throws Exception {
        int id = cuerpo(crear("10.107.0.3", SECRETO)).get("usuarioId").asInt();
        MvcResult r = entrar("10.107.0.3", id, SECRETO);
        assertEquals(200, r.getResponse().getStatus());
        JsonNode s = cuerpo(r);
        assertFalse(s.has("esNuevo"));
        assertEquals(id, s.get("usuarioId").asInt());
        tokenSirve(s);
    }

    @Test
    void entrar_conSecretoMalo_unUsuarioLocalOUnIdInexistente_dan401ConElMismoCuerpo() throws Exception {
        int id = cuerpo(crear("10.107.0.4", SECRETO)).get("usuarioId").asInt();
        Usuario local = new Usuario();
        local.setNombre("Local");
        local.setUsername("local-inv-" + System.nanoTime());
        local.setEmail("local-inv-" + System.nanoTime() + "@example.com");
        local.setContrasena("contrasenaDePrueba");
        local.setProveedorAuth("LOCAL");
        local.setFechaRegistro(LocalDateTime.now());
        em.persist(local);
        em.flush();

        MvcResult malo = entrar("10.107.0.4", id, "Z".repeat(43));
        MvcResult delLocal = entrar("10.107.0.4", local.getUsuarioId(), SECRETO);
        MvcResult inexistente = entrar("10.107.0.4", 2000000000, SECRETO);
        for (MvcResult r : List.of(malo, delLocal, inexistente)) {
            assertEquals(401, r.getResponse().getStatus());
            assertEquals(malo.getResponse().getContentAsString(), r.getResponse().getContentAsString());
        }
    }

    @Test
    void secretosFueraDeRango_dan400YNoCreanUsuario() throws Exception {
        long antes = contarUsuarios();
        assertEquals(400, crear("10.107.0.5", "a".repeat(39)).getResponse().getStatus());
        assertEquals(400, crear("10.107.0.5", "a".repeat(73)).getResponse().getStatus());
        assertEquals(400, crear("10.107.0.5", "a".repeat(42) + "+").getResponse().getStatus());
        assertEquals(400, crear("10.107.0.5", "a".repeat(42) + "=").getResponse().getStatus());
        assertEquals(antes, contarUsuarios());
        // Los límites sí valen.
        assertEquals(201, crear("10.107.0.5", "a".repeat(40)).getResponse().getStatus());
        assertEquals(201, crear("10.107.0.5", "a".repeat(72)).getResponse().getStatus());
    }

    @Test
    void crearInvitado_noManda_elCorreoDeBienvenida() throws Exception {
        assertEquals(201, crear("10.107.0.6", SECRETO).getResponse().getStatus());
        verify(correoBienvenida, never()).enviar(any());
        verify(correoBienvenida, never()).enviar(any(), any());
    }

    @Test
    void recuperacion_conElCorreoDeUnInvitado_noCreaCodigo() throws Exception {
        String email = cuerpo(crear("10.107.0.7", SECRETO)).get("email").asText();
        mockMvc.perform(post("/api/usuarios/recuperar")
                        .header("X-Forwarded-For", "10.107.0.7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk());
        em.flush();
        Number codigos = (Number) em.createNativeQuery(
                "SELECT count(*) FROM codigo_recuperacion WHERE email = :e")
                .setParameter("e", email).getSingleResult();
        assertEquals(0, codigos.intValue());
    }

    @Test
    void login_conElCorreoDeUnInvitado_falla() throws Exception {
        String email = cuerpo(crear("10.107.0.8", SECRETO)).get("email").asText();
        MvcResult r = mockMvc.perform(post("/api/usuarios/login")
                        .header("X-Forwarded-For", "10.107.0.8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"" + SECRETO + "\"}"))
                .andReturn();
        assertEquals(401, r.getResponse().getStatus());
        assertEquals("Correo o contraseña incorrectos", r.getResponse().getContentAsString());
    }

    @Test
    void laV44_ejecutadaTalCual_noFallaAunqueLaColumnaYaExista() throws Exception {
        String sql = new ClassPathResource("db/migration/V44__secreto_invitado.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertEquals(1, sentencias.size());
        em.createNativeQuery(sentencias.get(0)).executeUpdate();
        em.createNativeQuery(sentencias.get(0)).executeUpdate();
        Number columnas = (Number) em.createNativeQuery(
                "SELECT count(*) FROM information_schema.columns "
                        + "WHERE table_name = 'usuario' AND column_name = 'secreto_invitado'")
                .getSingleResult();
        assertEquals(1, columnas.intValue());
    }
}
