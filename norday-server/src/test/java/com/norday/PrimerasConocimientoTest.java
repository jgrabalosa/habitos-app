package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.EstadoPreferenciaCategoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioCategoriaPreferencia;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/conocimiento/pildoras/primeras (T-350): tres portadas para elegir la primera píldora. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PrimerasConocimientoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private int contador;

    @BeforeEach
    void preparar() {
        usuario = nuevoUsuario();
        em.flush();
        em.clear();
    }

    @Test
    void tresRamasEnQuiere_salenTresUnaDeCadaUnaEnElOrdenDeLasRamas_yLaPrimeraDeSuRuta() throws Exception {
        // Se crean desordenadas a propósito: el orden sale de la rama y de la ruta, no del id.
        Categoria c3 = rama("c", 3);
        Categoria c1 = rama("a", 1);
        Categoria c2 = rama("b", 2);
        Pildora p3 = nueva(c3, 1);
        nueva(c1, 2);
        Pildora p1 = nueva(c1, 1);
        Pildora p2 = nueva(c2, 1);
        nueva(c2, 2);
        nueva(c3, 2);
        quiere(c3, EstadoPreferenciaCategoria.QUIERE);
        quiere(c1, EstadoPreferenciaCategoria.QUIERE);
        quiere(c2, EstadoPreferenciaCategoria.QUIERE);
        portada(p1, "<svg id=\"p1\"/>");
        portada(p2, "<svg id=\"p2\"/>");
        portada(p3, "<svg id=\"p3\"/>");
        em.flush();
        em.clear();

        pedir()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pildoras", hasSize(3)))
                .andExpect(jsonPath("$.pildoras[0].pildora.id").value(p1.getPildoraId()))
                .andExpect(jsonPath("$.pildoras[0].pildora.rama.codigo").value(c1.getCodigo()))
                .andExpect(jsonPath("$.pildoras[0].portadaSvg").value("<svg id=\"p1\"/>"))
                .andExpect(jsonPath("$.pildoras[1].pildora.id").value(p2.getPildoraId()))
                .andExpect(jsonPath("$.pildoras[1].pildora.rama.codigo").value(c2.getCodigo()))
                .andExpect(jsonPath("$.pildoras[1].portadaSvg").value("<svg id=\"p2\"/>"))
                .andExpect(jsonPath("$.pildoras[2].pildora.id").value(p3.getPildoraId()))
                .andExpect(jsonPath("$.pildoras[2].pildora.rama.codigo").value(c3.getCodigo()))
                .andExpect(jsonPath("$.pildoras[2].portadaSvg").value("<svg id=\"p3\"/>"));
    }

    @Test
    void conCuatroRamasSalenTres_laNoQuiereNoSale_yLaRamaSinPildorasNoDejaHueco() throws Exception {
        Categoria c1 = rama("a", 1);
        Categoria c2 = rama("b", 2);
        Categoria vacia = rama("v", 3);
        Categoria c4 = rama("d", 4);
        Categoria c5 = rama("e", 5);
        Pildora p1 = nueva(c1, 1);
        nueva(c2, 1);
        nueva(c4, 1);
        Pildora p5 = nueva(c5, 1);
        quiere(c1, EstadoPreferenciaCategoria.QUIERE);
        quiere(c2, EstadoPreferenciaCategoria.NO_QUIERE);
        quiere(vacia, EstadoPreferenciaCategoria.QUIERE);
        quiere(c4, EstadoPreferenciaCategoria.QUIERE);
        quiere(c5, EstadoPreferenciaCategoria.QUIERE);
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.pildoras", hasSize(3)))
                .andExpect(jsonPath("$.pildoras[0].pildora.id").value(p1.getPildoraId()))
                .andExpect(jsonPath("$.pildoras[1].pildora.rama.codigo").value(c4.getCodigo()))
                .andExpect(jsonPath("$.pildoras[2].pildora.id").value(p5.getPildoraId()));
    }

    @Test
    void leidaDescartadaInactivaYDeNivelDos_noSalen_ySaleLaSiguienteDeSuRama() throws Exception {
        Categoria leida = rama("l", 1);
        Categoria descartada = rama("d", 2);
        Categoria inactiva = rama("i", 3);
        Categoria nivelDos = rama("n", 4);
        leer(nueva(leida, 1));
        Pildora siguienteLeida = nueva(leida, 2);
        descartar(nueva(descartada, 1));
        Pildora siguienteDescartada = nueva(descartada, 2);
        Pildora apagada = nueva(inactiva, 1);
        apagada.setActiva(false);
        nueva(nivelDos, 1, 2);
        for (Categoria c : List.of(leida, descartada, inactiva, nivelDos)) {
            quiere(c, EstadoPreferenciaCategoria.QUIERE);
        }
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.pildoras", hasSize(2)))
                .andExpect(jsonPath("$.pildoras[0].pildora.id").value(siguienteLeida.getPildoraId()))
                .andExpect(jsonPath("$.pildoras[1].pildora.id").value(siguienteDescartada.getPildoraId()));
    }

    @Test
    void sinNingunaSaleLaListaVacia_ySinDibujoPortadaEsNulaYPresente() throws Exception {
        pedir()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pildoras", hasSize(0)));

        Categoria c = rama("a", 1);
        nueva(c, 1);
        quiere(c, EstadoPreferenciaCategoria.QUIERE);
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.pildoras", hasSize(1)))
                .andExpect(jsonPath("$.pildoras[0]", hasKey("portadaSvg")))
                .andExpect(jsonPath("$.pildoras[0].portadaSvg").value(nullValue()));
    }

    @Test
    void lasQueSalenSeAbren_yAdmitenLaColaDosVecesSinCrearFilasNuevas() throws Exception {
        Categoria c1 = rama("a", 1);
        Categoria c2 = rama("b", 2);
        Pildora p1 = nueva(c1, 1);
        Pildora p2 = nueva(c2, 1);
        quiere(c1, EstadoPreferenciaCategoria.QUIERE);
        quiere(c2, EstadoPreferenciaCategoria.QUIERE);
        em.flush();
        em.clear();

        String antes = filas();
        pedir().andExpect(jsonPath("$.pildoras", hasSize(2)));
        pedir();
        em.flush();
        em.clear();
        assertEquals(antes, filas());

        for (Pildora p : List.of(p1, p2)) {
            mockMvc.perform(get("/api/conocimiento/pildoras/" + p.getPildoraId())
                            .header("Authorization", token()))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/conocimiento/pildoras/" + p2.getPildoraId() + "/cola")
                        .header("Authorization", token()))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        String trasUna = filas();
        mockMvc.perform(post("/api/conocimiento/pildoras/" + p2.getPildoraId() + "/cola")
                        .header("Authorization", token()))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        assertEquals(trasUna, filas());
    }

    @Test
    void sinTokenEs401() throws Exception {
        mockMvc.perform(get("/api/conocimiento/pildoras/primeras")).andExpect(status().isUnauthorized());
    }

    // --- ayudas ---

    private String filas() {
        return em.createQuery("SELECT up.id, up.estado FROM UsuarioPildora up WHERE up.usuario.usuarioId = :u ORDER BY up.id")
                .setParameter("u", usuario.getUsuarioId()).getResultList()
                .stream().map(f -> java.util.Arrays.toString((Object[]) f)).toList().toString();
    }

    private ResultActions pedir() throws Exception {
        return mockMvc.perform(get("/api/conocimiento/pildoras/primeras").header("Authorization", token()));
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
    }

    private Categoria rama(String marca, int orden) {
        Categoria c = new Categoria("RAMA_PRIM_" + marca + "_" + System.nanoTime(), "Rama de prueba", null,
                "#E07A5F", "icono", orden);
        em.persist(c);
        return c;
    }

    private Pildora nueva(Categoria rama, int ordenEnLaRuta) {
        return nueva(rama, ordenEnLaRuta, 1);
    }

    private final List<Temario> rutas = new ArrayList<>();

    private Pildora nueva(Categoria rama, int ordenEnLaRuta, int nivel) {
        contador++;
        Temario ruta = rutas.stream().filter(t -> t.getCategoria() == rama).findFirst().orElseGet(() -> {
            Temario t = new Temario("temario-prim-" + System.nanoTime(), rama, "Ruta de prueba", null, 1);
            em.persist(t);
            rutas.add(t);
            return t;
        });
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
        p.setCodigo("pildora-prim-" + System.nanoTime() + "-" + contador);
        p.setTemario(ruta);
        p.setNivel(nivel);
        p.setOrdenTemario(ordenEnLaRuta);
        em.persist(p);
        em.persist(new PildoraCategoria(p, rama, true));
        return p;
    }

    private void portada(Pildora p, String svg) {
        PildoraTarjeta t = new PildoraTarjeta(p, 1, "Apertura de prueba", TipoTarjeta.NORI_APERTURA);
        t.setVisualSvg(svg);
        em.persist(t);
    }

    private void quiere(Categoria c, EstadoPreferenciaCategoria estado) {
        em.persist(new UsuarioCategoriaPreferencia(em.find(Usuario.class, usuario.getUsuarioId()), c, estado,
                LocalDateTime.of(2026, 11, 1, 8, 0)));
    }

    private void leer(Pildora p) {
        em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), p, UUID.randomUUID(),
                LocalDate.of(2026, 11, 20), LocalDateTime.of(2026, 11, 20, 12, 0)));
    }

    private void descartar(Pildora p) {
        em.persist(new UsuarioPildora(em.find(Usuario.class, usuario.getUsuarioId()), p,
                EstadoPildora.DESCARTADA, 1, LocalDateTime.of(2026, 11, 20, 12, 0)));
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Primeras");
        u.setUsername("test-prim-" + System.nanoTime());
        u.setEmail("test-prim-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
