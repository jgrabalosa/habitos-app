package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.service.FusionadorConocimiento;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Lo que gana una lectura en su subtema (T-371), por HTTP contra Postgres de
 * verdad: la cuenta, la medalla y si salen píldoras nuevas; una vez cada cosa,
 * y lo mismo en un reintento.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlAcabarConocimientoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private MascotaService mascotaService;
    @Autowired private FusionadorConocimiento fusionador;

    @MockitoSpyBean private RelojConocimiento reloj;
    // El mismo par de espías que los demás tests de Conocimiento: comparten contexto.
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(Instant.parse("2026-11-21T21:30:00Z")).when(reloj).ahora();
        usuario = nuevoUsuario();
        Categoria rama = new Categoria("RAMA_ACA_" + System.nanoTime(), "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-aca-" + System.nanoTime(), rama, "Uno", null, 1);
        em.persist(ruta);
        em.flush();
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
    }

    @Test
    void unSubtemaDeDoceDeCaboARabo() throws Exception {
        List<Integer> p = pildoras(1, 6);
        p.addAll(pildoras(2, 4));
        p.addAll(pildoras(3, 2));

        List<String> pasos = new ArrayList<>();
        for (int id : p) {
            String clave = UUID.randomUUID().toString();
            JsonNode r = leer(clave, id);
            pasos.add(r.at("/subtema/leidas").asInt() + "/" + r.at("/subtema/total").asInt() + " "
                    + r.get("medallas") + (r.get("hanSalido").asBoolean() ? " nuevas" : ""));
            // El reintento: lo mismo, sin ganarlo otra vez.
            JsonNode otra = leer(clave, id);
            assertEquals(r.get("medallas"), otra.get("medallas"));
            assertEquals(r.get("hanSalido"), otra.get("hanSalido"));
            assertEquals(r.get("subtema"), otra.get("subtema"));
        }
        assertEquals(List.of("1/12 []", "2/12 [] nuevas", "3/12 [1]", "4/12 []", "5/12 [] nuevas", "6/12 [2]",
                "7/12 []", "8/12 []", "9/12 [3]", "10/12 []", "11/12 []", "12/12 [4]"), pasos);
        assertEquals("Uno", leer(UUID.randomUUID().toString(), p.get(0)).at("/subtema/titulo").asText());
        assertEquals(List.of(3, 4), guardado(usuario));
    }

    @Test
    void abrirUnNivelVacioNoDiceQueHanSalidoYReleerNoDaNada() throws Exception {
        List<Integer> p = pildoras(1, 2);
        JsonNode r = leer(UUID.randomUUID().toString(), p.get(0));
        assertFalse(r.get("hanSalido").asBoolean());
        assertEquals("[2]", r.get("medallas").toString(), "con dos, la primera ya es la mitad");

        JsonNode releida = leer(UUID.randomUUID().toString(), p.get(0));
        assertEquals("[]", releida.get("medallas").toString());
        assertEquals(1, releida.at("/subtema/leidas").asInt());
        assertEquals("[4]", leer(UUID.randomUUID().toString(), p.get(1)).get("medallas").toString());
    }

    @Test
    void siElSubtemaCreceLoGanadoSigueYNoSeVuelveADar() throws Exception {
        List<Integer> p = pildoras(1, 4);
        assertEquals("[1]", leer(UUID.randomUUID().toString(), p.get(0)).get("medallas").toString());
        p.addAll(pildoras(1, 8));

        // 2 y 3 de 12: el primer cuarto ya lo tenía.
        for (int i = 1; i <= 2; i++) {
            assertEquals("[]", leer(UUID.randomUUID().toString(), p.get(i)).get("medallas").toString());
        }
        assertEquals(1, guardado(usuario).get(1));
    }

    @Test
    void unaRetiradaNoCuentaYLaRachaVaEnLaRespuesta() throws Exception {
        List<Integer> p = pildoras(1, 3);
        em.find(Pildora.class, p.get(0)).setActiva(false);

        JsonNode r = leer(UUID.randomUUID().toString(), p.get(0));

        assertEquals(0, r.at("/subtema/leidas").asInt());
        assertEquals(2, r.at("/subtema/total").asInt());
        assertEquals("[]", r.get("medallas").toString());
        assertEquals(1, r.at("/racha/dias").asInt());
        assertTrue(r.at("/racha/hoyCuenta").asBoolean());

        // Y de un subtema retirado entero, sin cuenta.
        em.find(Temario.class, ruta.getTemarioId()).setActivo(false);
        assertTrue(leer(UUID.randomUUID().toString(), p.get(1)).get("subtema").isNull());
    }

    @Test
    void alJuntarseLasLecturasDeLosDosDejanLaMedallaGuardada() {
        List<Integer> p = pildoras(1, 12);
        Usuario invitado = nuevoUsuario();
        lectura(usuario, p.get(0));
        lectura(invitado, p.get(1));
        lectura(invitado, p.get(2));
        em.flush();
        em.clear();

        fusionador.fusionar(em.find(Usuario.class, invitado.getUsuarioId()),
                em.find(Usuario.class, usuario.getUsuarioId()));
        em.flush();
        em.clear();

        assertEquals(1, guardado(usuario).get(1));
    }

    // --- ayudas ---

    private JsonNode leer(String clave, int pildoraId) throws Exception {
        em.flush();
        em.clear();
        String respuesta = mockMvc.perform(post("/api/conocimiento/lecturas")
                        .header("Authorization", "Bearer "
                                + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + clave + "\",\"pildoraId\":" + pildoraId
                                + ",\"leidaUtc\":\"2026-11-21T21:29:00Z\"}"))
                .andReturn().getResponse().getContentAsString();
        em.flush();
        em.clear();
        return json.readTree(respuesta);
    }

    /** {nivel abierto, medallas} guardados de la ruta. */
    private List<Integer> guardado(Usuario quien) {
        UsuarioTemario fila = em.createQuery("SELECT ut FROM UsuarioTemario ut WHERE ut.usuario.usuarioId = :u "
                        + "AND ut.temario.temarioId = :t", UsuarioTemario.class)
                .setParameter("u", quien.getUsuarioId()).setParameter("t", ruta.getTemarioId()).getSingleResult();
        return List.of(fila.getNivelAbierto(), fila.getMedallas());
    }

    private void lectura(Usuario quien, int pildoraId) {
        LocalDate dia = LocalDate.of(2026, 11, 20);
        em.persist(new LecturaPildora(quien, em.find(Pildora.class, pildoraId), UUID.randomUUID(), dia,
                dia.atTime(12, 0)));
    }

    private List<Integer> pildoras(int nivel, int cuantas) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            contador++;
            Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-aca-" + System.nanoTime() + "-" + contador);
            p.setTemario(em.find(Temario.class, ruta.getTemarioId()));
            p.setNivel(nivel);
            p.setOrdenTemario(contador);
            em.persist(p);
            ids.add(p.getPildoraId());
        }
        em.flush();
        return ids;
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Al Acabar");
        u.setUsername("test-aca-" + System.nanoTime());
        u.setEmail("test-aca-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.of(2026, 11, 1, 8, 0));
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
