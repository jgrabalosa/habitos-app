package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.CorreoBienvenidaService;
import com.norday.core.service.UsuarioService;
import com.norday.enfoque.service.RelojEnfoque;
import com.norday.gamificacion.service.MascotaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las etiquetas propias de Norday Focus (T-216a) de punta a punta: la API, la
 * sesión con etiqueta, el resumen por etiqueta y los datos del usuario
 * (limpiar, exportar y juntar). Solo HTTP y SQL: así compila y se ve en rojo
 * sin el código de las etiquetas.
 *
 * Con @Transactional, como JuntarInvitadoTest: las sesiones de aquí no llevan
 * hábito (la que lo lleva se rechaza antes de guardarse), así que el alta no
 * llega a DestinoMinutos, que no admite una transacción abierta. "Ahora" es el
 * viernes 9-oct-2026 a las 10:00 de Madrid (RelojEnfoque).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EtiquetasEnfoqueTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate JUEVES = LocalDate.of(2026, 10, 8);
    private static final LocalDate VIERNES = LocalDate.of(2026, 10, 9);
    private static final Instant AHORA = VIERNES.atTime(10, 0).atZone(MADRID).toInstant();
    private static final String SECRETO = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP_-0123456789".substring(0, 43);

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UsuarioService usuarioService;
    @Autowired private MascotaService mascotaService;

    @MockitoSpyBean
    private RelojEnfoque reloj;

    @MockitoBean
    private CorreoBienvenidaService correoBienvenida;

    @PersistenceContext
    private EntityManager em;

    @BeforeEach
    void ahora() {
        doReturn(AHORA).when(reloj).ahora();
    }

    // ── Datos ────────────────────────────────────────────────────

    private int usuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Etiquetas");
        u.setUsername("test-etq-" + System.nanoTime());
        u.setEmail("test-etq-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        em.flush();
        mascotaService.obtenerOCrear(u.getUsuarioId());
        return u.getUsuarioId();
    }

    private String token(int usuarioId) {
        return jwtUtil.generateToken(usuarioId, "test-etq@example.com");
    }

    private JsonNode leer(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private ResultActions crear(int usuarioId, String cuerpo) throws Exception {
        return mockMvc.perform(post("/api/enfoque/etiquetas")
                .header("Authorization", "Bearer " + token(usuarioId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    /** Crea una etiqueta y devuelve su id. */
    private int etiqueta(int usuarioId, String nombre, String color) throws Exception {
        MvcResult r = crear(usuarioId, "{\"nombre\":\"" + nombre + "\",\"color\":\"" + color + "\"}")
                .andExpect(status().isCreated()).andReturn();
        return leer(r).get("id").asInt();
    }

    private ResultActions cambiar(int usuarioId, int id, String cuerpo) throws Exception {
        return mockMvc.perform(put("/api/enfoque/etiquetas/" + id)
                .header("Authorization", "Bearer " + token(usuarioId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private ResultActions archivar(int usuarioId, int id) throws Exception {
        return mockMvc.perform(delete("/api/enfoque/etiquetas/" + id)
                .header("Authorization", "Bearer " + token(usuarioId)));
    }

    private ResultActions lista(int usuarioId) throws Exception {
        return mockMvc.perform(get("/api/enfoque/etiquetas").header("Authorization", "Bearer " + token(usuarioId)));
    }

    /** Una sesión de {@code minutos} que empieza {@code haceMin} minutos antes de ahora. */
    private static String sesion(String clave, int haceMin, int minutos, String estado, Integer etiqueta,
                                 Integer habito) {
        Instant inicio = AHORA.minusSeconds(haceMin * 60L);
        String destino = habito == null ? "null" : "{\"tipo\":\"habito\",\"id\":" + habito + "}";
        String deEtiqueta = etiqueta == null ? "" : ",\"etiqueta\":" + etiqueta;
        int objetivo = Math.max(10, ((minutos + 4) / 5) * 5);
        return "{\"clave\":\"" + clave + "\",\"inicioUtc\":\"" + inicio + "\",\"duracionSeg\":" + minutos * 60
                + ",\"duracionObjetivoMin\":" + objetivo + ",\"estado\":\"" + estado + "\",\"destino\":" + destino
                + deEtiqueta + "}";
    }

    private ResultActions enviar(int usuarioId, String cuerpo) throws Exception {
        return mockMvc.perform(post("/api/enfoque/sesiones")
                .header("Authorization", "Bearer " + token(usuarioId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private long numero(String sql, Object... pares) {
        em.flush();
        var q = em.createNativeQuery(sql);
        for (int k = 0; k < pares.length; k += 2) {
            q.setParameter((String) pares[k], pares[k + 1]);
        }
        Object r = q.getSingleResult();
        return r == null ? 0 : ((Number) r).longValue();
    }

    /** La etiqueta_ref de la sesión con esa clave; 0 si no lleva. */
    private long etiquetaDeLaSesion(String clave) {
        return numero("SELECT COALESCE(etiqueta_ref, 0) FROM sesion_enfoque WHERE clave = CAST(:c AS UUID)",
                "c", clave);
    }

    // ── La API de las etiquetas ──────────────────────────────────

    @Test
    void crear_listar_renombrar_cambiarColorYOrden_yArchivar() throws Exception {
        int u = usuario();
        crear(u, "{\"nombre\":\"  Estudio  \",\"color\":\"lavanda\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Estudio"))
                .andExpect(jsonPath("$.color").value("lavanda"))
                .andExpect(jsonPath("$.orden").value(0));
        int trabajo = etiqueta(u, "Trabajo", "menta");

        lista(u).andExpect(status().isOk())
                .andExpect(jsonPath("$.etiquetas", hasSize(2)))
                .andExpect(jsonPath("$.etiquetas[0].nombre").value("Estudio"))
                .andExpect(jsonPath("$.etiquetas[1].nombre").value("Trabajo"))
                .andExpect(jsonPath("$.etiquetas[1].orden").value(1));

        // Un null es «sin cambio»: solo cambia lo que llega.
        cambiar(u, trabajo, "{\"nombre\":\"Oficina\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Oficina"))
                .andExpect(jsonPath("$.color").value("menta"));
        cambiar(u, trabajo, "{\"color\":\"coral\",\"orden\":0}").andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Oficina"))
                .andExpect(jsonPath("$.color").value("coral"))
                .andExpect(jsonPath("$.orden").value(0));
        // Con el mismo orden, manda el id: Estudio (más antigua) primero.
        lista(u).andExpect(jsonPath("$.etiquetas[0].nombre").value("Estudio"))
                .andExpect(jsonPath("$.etiquetas[1].nombre").value("Oficina"));

        archivar(u, trabajo).andExpect(status().isNoContent());
        lista(u).andExpect(jsonPath("$.etiquetas", hasSize(1)))
                .andExpect(jsonPath("$.etiquetas[0].nombre").value("Estudio"));
        // Archivar no la borra.
        assertEquals(1, numero("SELECT count(*) FROM etiqueta_enfoque WHERE id = :id AND archivada", "id", trabajo));
        // Ya archivada: ni cambiarla ni archivarla otra vez.
        cambiar(u, trabajo, "{\"nombre\":\"Otra\"}").andExpect(status().isNotFound());
        archivar(u, trabajo).andExpect(status().isNotFound());
    }

    @Test
    void elNombreRepetido_409_tambienConOtrasMayusculas_yElArchivadoSePuedeVolverACrear() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        int lectura = etiqueta(u, "Lectura", "sol");
        crear(u, "{\"nombre\":\"Estudio\",\"color\":\"menta\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ya tienes una etiqueta con ese nombre."));
        crear(u, "{\"nombre\":\"ESTUDIO\",\"color\":\"menta\"}").andExpect(status().isConflict());
        // Renombrar a uno que ya existe, también; a sí misma con otras mayúsculas, no.
        cambiar(u, lectura, "{\"nombre\":\"estudio\"}").andExpect(status().isConflict());
        cambiar(u, estudio, "{\"nombre\":\"ESTUDIO\"}").andExpect(status().isOk());

        archivar(u, estudio).andExpect(status().isNoContent());
        crear(u, "{\"nombre\":\"Estudio\",\"color\":\"cielo\"}").andExpect(status().isCreated());
    }

    @Test
    void laDecimotercera_400_yLasReglasDelNombreYElColor() throws Exception {
        int u = usuario();
        for (int k = 1; k <= 12; k++) {
            etiqueta(u, "Etiqueta " + k, "rosa");
        }
        crear(u, "{\"nombre\":\"Una más\",\"color\":\"rosa\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Puedes tener como mucho 12 etiquetas. Borra alguna para crear otra."));

        int otro = usuario();
        crear(otro, "{\"nombre\":\"   \",\"color\":\"rosa\"}").andExpect(status().isBadRequest());
        crear(otro, "{\"color\":\"rosa\"}").andExpect(status().isBadRequest());
        crear(otro, "{\"nombre\":\"" + "x".repeat(25) + "\",\"color\":\"rosa\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El nombre de la etiqueta tiene que tener entre 1 y 24 caracteres."));
        crear(otro, "{\"nombre\":\"" + "x".repeat(24) + "\",\"color\":\"rosa\"}").andExpect(status().isCreated());
        crear(otro, "{\"nombre\":\"Rojo\",\"color\":\"rojo\"}").andExpect(status().isBadRequest());
        crear(otro, "{\"nombre\":\"Rojo\"}").andExpect(status().isBadRequest());
        int rojo = etiqueta(otro, "Rojo", "coral");
        cambiar(otro, rojo, "{\"orden\":-1}").andExpect(status().isBadRequest());
        cambiar(otro, rojo, "{\"color\":\"negro\"}").andExpect(status().isBadRequest());
    }

    @Test
    void laDeOtroUsuario_404_yNoLaToca() throws Exception {
        int duena = usuario();
        int otro = usuario();
        int estudio = etiqueta(duena, "Estudio", "lavanda");
        cambiar(otro, estudio, "{\"nombre\":\"Mía\"}").andExpect(status().isNotFound());
        archivar(otro, estudio).andExpect(status().isNotFound());
        cambiar(duena, 999999, "{\"nombre\":\"Nada\"}").andExpect(status().isNotFound());
        lista(otro).andExpect(jsonPath("$.etiquetas", hasSize(0)));
        lista(duena).andExpect(jsonPath("$.etiquetas[0].nombre").value("Estudio"));
    }

    // ── La sesión con etiqueta ───────────────────────────────────

    @Test
    void unaSesionConEtiqueta_laGuarda_yLaDevuelve_tambienEnElHistorial() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.etiqueta.id").value(estudio))
                .andExpect(jsonPath("$.sesion.etiqueta.nombre").value("Estudio"))
                .andExpect(jsonPath("$.sesion.etiqueta.color").value("lavanda"))
                .andExpect(jsonPath("$.sesion.destino").value(nullValue()));
        assertEquals(estudio, etiquetaDeLaSesion(clave));

        // Sin etiqueta, como la APK de antes: etiqueta null.
        enviar(u, sesion(UUID.randomUUID().toString(), 90, 25, "COMPLETADA", null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.etiqueta").value(nullValue()));

        mockMvc.perform(get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sesiones[0].etiqueta.nombre").value("Estudio"))
                .andExpect(jsonPath("$.sesiones[1].etiqueta").value(nullValue()));

        // Archivada, la sesión la conserva (y su nombre en el historial).
        archivar(u, estudio).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/enfoque/sesiones").header("Authorization", "Bearer " + token(u)))
                .andExpect(jsonPath("$.sesiones[0].etiqueta.nombre").value("Estudio"));
    }

    @Test
    void conEtiquetaYHabitoALaVez_400_yNoGuardaNada() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        enviar(u, sesion(UUID.randomUUID().toString(), 40, 25, "COMPLETADA", estudio, 7))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Una sesión lleva un hábito o una etiqueta, no las dos."));
        assertEquals(0, numero("SELECT count(*) FROM sesion_enfoque WHERE usuario_ref = :u", "u", u));
    }

    @Test
    void conUnaEtiquetaDeOtro_oArchivada_seGuardaSinEtiqueta_yElReintentoEsElMismo() throws Exception {
        int u = usuario();
        int otro = usuario();
        int ajena = etiqueta(otro, "Ajena", "sol");
        String clave = UUID.randomUUID().toString();
        String cuerpo = sesion(clave, 40, 25, "COMPLETADA", ajena, null);
        enviar(u, cuerpo).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.etiqueta").value(nullValue()));
        assertEquals(0, etiquetaDeLaSesion(clave));
        // El reintento con la misma (que sigue sin valer) es la misma petición.
        enviar(u, cuerpo).andExpect(status().isOk())
                .andExpect(jsonPath("$.sesion.etiqueta").value(nullValue()));

        int vieja = etiqueta(u, "Vieja", "rosa");
        archivar(u, vieja).andExpect(status().isNoContent());
        String otraClave = UUID.randomUUID().toString();
        enviar(u, sesion(otraClave, 90, 25, "COMPLETADA", vieja, null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sesion.etiqueta").value(nullValue()));
        assertEquals(0, etiquetaDeLaSesion(otraClave));
    }

    @Test
    void laIdempotencia_conLaMismaEtiqueta200_conOtra409_yArchivadaDespuesSigue200() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        int trabajo = etiqueta(u, "Trabajo", "menta");
        String clave = UUID.randomUUID().toString();
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isCreated());

        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.sesion.etiqueta.id").value(estudio));
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", trabajo, null)).andExpect(status().isConflict());
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", null, null)).andExpect(status().isConflict());

        // La cola sin conexión reintenta después de archivarla: sigue siendo la misma.
        archivar(u, estudio).andExpect(status().isNoContent());
        enviar(u, sesion(clave, 40, 25, "COMPLETADA", estudio, null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.sesion.etiqueta.nombre").value("Estudio"));
        assertEquals(estudio, etiquetaDeLaSesion(clave));

        // Guardada sin etiqueta, el reintento con una que sí vale es otra petición.
        String sinEtiqueta = UUID.randomUUID().toString();
        enviar(u, sesion(sinEtiqueta, 90, 25, "COMPLETADA", null, null)).andExpect(status().isCreated());
        enviar(u, sesion(sinEtiqueta, 90, 25, "COMPLETADA", trabajo, null)).andExpect(status().isConflict());
    }

    // ── El resumen ───────────────────────────────────────────────

    @Test
    void elResumen_porEtiqueta_conUnaArchivada_ySinContarLasPerdidas() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        int trabajo = etiqueta(u, "Trabajo", "menta");
        int lectura = etiqueta(u, "Lectura", "sol");
        enviar(u, sesion(UUID.randomUUID().toString(), 30, 20, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 60, 20, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 120, 45, "TERMINADA", trabajo, null))
                .andExpect(status().isCreated());
        // Perdida: ni suma ni sale.
        enviar(u, sesion(UUID.randomUUID().toString(), 180, 15, "PERDIDA", lectura, null))
                .andExpect(status().isCreated());
        enviar(u, sesion(UUID.randomUUID().toString(), 240, 10, "COMPLETADA", null, null))
                .andExpect(status().isCreated());
        // Archivada con minutos en el rango: sale.
        archivar(u, trabajo).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/enfoque/resumen")
                        .param("desde", JUEVES.toString()).param("hasta", VIERNES.toString())
                        .header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMinutos").value(95))
                .andExpect(jsonPath("$.etiquetas", hasSize(2)))
                .andExpect(jsonPath("$.etiquetas[0].id").value(trabajo))
                .andExpect(jsonPath("$.etiquetas[0].nombre").value("Trabajo"))
                .andExpect(jsonPath("$.etiquetas[0].color").value("menta"))
                .andExpect(jsonPath("$.etiquetas[0].minutos").value(45))
                .andExpect(jsonPath("$.etiquetas[0].sesiones").value(1))
                .andExpect(jsonPath("$.etiquetas[1].nombre").value("Estudio"))
                .andExpect(jsonPath("$.etiquetas[1].minutos").value(40))
                .andExpect(jsonPath("$.etiquetas[1].sesiones").value(2))
                .andExpect(jsonPath("$.sinEtiqueta.minutos").value(10))
                .andExpect(jsonPath("$.sinEtiqueta.sesiones").value(1));
    }

    // ── Datos del usuario ────────────────────────────────────────

    @Test
    void laBaja_borraLasEtiquetasYLasSesiones() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        int vieja = etiqueta(u, "Vieja", "rosa");
        archivar(u, vieja).andExpect(status().isNoContent());
        enviar(u, sesion(UUID.randomUUID().toString(), 40, 25, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated());

        // Como en una petición propia: sin las entidades que han dejado las de antes.
        em.flush();
        em.clear();
        usuarioService.eliminarCuenta(u);

        assertEquals(0, numero("SELECT count(*) FROM etiqueta_enfoque WHERE usuario_ref = :u", "u", u));
        assertEquals(0, numero("SELECT count(*) FROM sesion_enfoque WHERE usuario_ref = :u", "u", u));
    }

    @Test
    void laExportacion_llevaLasEtiquetas_yCadaSesionConElNombreDeLaSuya() throws Exception {
        int u = usuario();
        int estudio = etiqueta(u, "Estudio", "lavanda");
        int vieja = etiqueta(u, "Vieja", "rosa");
        archivar(u, vieja).andExpect(status().isNoContent());
        enviar(u, sesion(UUID.randomUUID().toString(), 40, 25, "COMPLETADA", estudio, null))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/usuarios/" + u + "/exportar").header("Authorization", "Bearer " + token(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enfoque.etiquetas", hasSize(2)))
                .andExpect(jsonPath("$.enfoque.etiquetas[0].nombre").value("Estudio"))
                .andExpect(jsonPath("$.enfoque.etiquetas[0].color").value("lavanda"))
                .andExpect(jsonPath("$.enfoque.etiquetas[0].archivada").value(false))
                .andExpect(jsonPath("$.enfoque.etiquetas[1].nombre").value("Vieja"))
                .andExpect(jsonPath("$.enfoque.etiquetas[1].archivada").value(true))
                .andExpect(jsonPath("$.enfoque.sesiones[0].etiqueta").value("Estudio"));
    }

    // ── Juntar un invitado (T-213) ───────────────────────────────

    private JsonNode crearInvitado(String ip) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/usuarios/invitado")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secreto\":\"" + SECRETO + "\"}"))
                .andReturn();
        assertEquals(201, r.getResponse().getStatus());
        return leer(r);
    }

    /** Una cuenta de correo de verdad: un invitado convertido. */
    private int crearCuenta(String ip, String email) throws Exception {
        JsonNode s = crearInvitado(ip);
        int id = s.get("usuarioId").asInt();
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + id + "/convertir")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + s.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus());
        return id;
    }

    private void juntar(String ip, JsonNode invitado, String email) throws Exception {
        // Como en una petición propia: sin las entidades que han dejado las de antes.
        em.flush();
        em.clear();
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + invitado.get("usuarioId").asInt() + "/juntar")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + invitado.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
    }

    /** Los nombres de las etiquetas no archivadas del usuario, por orden. */
    private List<String> activas(int usuarioId) {
        em.flush();
        em.clear();
        List<String> nombres = new ArrayList<>();
        for (Object n : em.createNativeQuery("SELECT nombre FROM etiqueta_enfoque WHERE usuario_ref = :u "
                + "AND NOT archivada ORDER BY orden, id").setParameter("u", usuarioId).getResultList()) {
            nombres.add(n.toString());
        }
        return nombres;
    }

    @Test
    void juntar_conElMismoNombre_lasSesionesPasanALaDeLaCuenta_yLaDelInvitadoSeArchiva() throws Exception {
        String ip = "10.21.6.1";
        String email = "etq-juntar-" + System.nanoTime() + "@example.com";
        int cuenta = crearCuenta(ip, email);
        int estudioCuenta = etiqueta(cuenta, "Estudio", "lavanda");
        etiqueta(cuenta, "Trabajo", "menta");

        JsonNode invitado = crearInvitado(ip);
        int inv = invitado.get("usuarioId").asInt();
        int estudioInvitado = etiqueta(inv, "ESTUDIO", "sol");
        int cocina = etiqueta(inv, "Cocina", "coral");
        String deEstudio = UUID.randomUUID().toString();
        String deCocina = UUID.randomUUID().toString();
        enviar(inv, sesion(deEstudio, 40, 25, "COMPLETADA", estudioInvitado, null)).andExpect(status().isCreated());
        enviar(inv, sesion(deCocina, 90, 25, "COMPLETADA", cocina, null)).andExpect(status().isCreated());

        juntar(ip, invitado, email);

        assertEquals(List.of("Estudio", "Trabajo", "Cocina"), activas(cuenta));
        // La sesión del Estudio del invitado, a la de la cuenta; la de Cocina, con la suya (que ya es de la cuenta).
        assertEquals(estudioCuenta, etiquetaDeLaSesion(deEstudio));
        assertEquals(cocina, etiquetaDeLaSesion(deCocina));
        assertEquals(cuenta, numero("SELECT usuario_ref FROM etiqueta_enfoque WHERE id = :id", "id", cocina));
        // La del invitado, archivada en la cuenta.
        assertEquals(1, numero("SELECT count(*) FROM etiqueta_enfoque WHERE id = :id AND archivada "
                + "AND usuario_ref = :u", "id", estudioInvitado, "u", cuenta));
        assertEquals(2, numero("SELECT count(*) FROM sesion_enfoque WHERE usuario_ref = :u", "u", cuenta));
    }

    @Test
    void juntar_porEncimaDeDoce_lasQueSobranDelInvitadoPasanArchivadas() throws Exception {
        String ip = "10.21.6.2";
        String email = "etq-doce-" + System.nanoTime() + "@example.com";
        int cuenta = crearCuenta(ip, email);
        for (int k = 1; k <= 10; k++) {
            etiqueta(cuenta, "Cuenta " + k, "lavanda");
        }
        JsonNode invitado = crearInvitado(ip);
        int inv = invitado.get("usuarioId").asInt();
        for (int k = 1; k <= 4; k++) {
            etiqueta(inv, "Invitado " + k, "menta");
        }
        // Una que se repite: no cuenta para las doce (se archiva al juntar).
        etiqueta(inv, "cuenta 1", "sol");

        juntar(ip, invitado, email);

        List<String> esperadas = new ArrayList<>();
        for (int k = 1; k <= 10; k++) esperadas.add("Cuenta " + k);
        esperadas.add("Invitado 1");
        esperadas.add("Invitado 2");
        assertEquals(esperadas, activas(cuenta));
        assertEquals(15, numero("SELECT count(*) FROM etiqueta_enfoque WHERE usuario_ref = :u", "u", cuenta));
        assertEquals(1, numero("SELECT count(*) FROM etiqueta_enfoque WHERE usuario_ref = :u AND archivada "
                + "AND nombre = 'Invitado 4'", "u", cuenta));
    }
}
