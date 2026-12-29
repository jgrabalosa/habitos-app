package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoFuente;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.model.dto.MatchDTO;
import com.norday.conocimiento.service.FusionadorConocimiento;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.MatchService;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.conocimiento.service.SorteoConocimiento;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Match (T-369) contra Postgres de verdad: qué sale, en qué orden, cuándo
 * vuelve lo apartado y por qué se acaba. Sin azar: el sorteo no desordena nada
 * salvo en el test que lo mira, así que salen en el orden del contenido.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MatchConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private MatchService matchService;
    @Autowired private FusionadorConocimiento fusionador;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;
    @MockitoSpyBean private SorteoConocimiento sorteo;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Categoria tema;
    private Temario uno;
    private int contador;
    private Instant ahora = AHORA;

    @BeforeEach
    void preparar() {
        doAnswer(i -> ahora).when(reloj).ahora();
        doNothing().when(sorteo).barajar(anyList());
        usuario = nuevoUsuario();
        tema = new Categoria("TEMA_MAT_" + System.nanoTime(), "Tema de prueba", null, null, null, 1);
        em.persist(tema);
        uno = subtema("Uno", 1);
    }

    // --- Qué sale ---

    @Test
    void daVariasConSuPortadaSuLibroYLaCuentaDelSubtema() throws Exception {
        List<Pildora> p = pildoras(uno, 1, 6);
        PildoraTarjeta portada = new PildoraTarjeta(p.get(0), 1, "Hola", TipoTarjeta.NORI_APERTURA);
        portada.setVisualSvg("<svg id=\"portada\"/>");
        em.persist(portada);
        fuente(p.get(0), "Segundo libro", "Otra autora", 2);
        fuente(p.get(0), "Un libro de prueba", "Autora de prueba", 1);

        pedir(get("/api/conocimiento/match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pildoras.length()").value(5))
                .andExpect(jsonPath("$.pildoras[0].pildora.id").value(p.get(0).getPildoraId()))
                .andExpect(jsonPath("$.pildoras[0].pildora.gancho").value("Gancho de prueba"))
                .andExpect(jsonPath("$.pildoras[0].pildora.version").value(1))
                .andExpect(jsonPath("$.pildoras[0].pildora.rama.nombre").value("Tema de prueba"))
                .andExpect(jsonPath("$.pildoras[0].libro").value("Un libro de prueba"))
                .andExpect(jsonPath("$.pildoras[0].autor").value("Autora de prueba"))
                .andExpect(jsonPath("$.pildoras[0].portadaSvg").value("<svg id=\"portada\"/>"))
                .andExpect(jsonPath("$.pildoras[0].subtema.titulo").value("Uno"))
                .andExpect(jsonPath("$.pildoras[0].subtema.leidas").value(0))
                .andExpect(jsonPath("$.pildoras[0].subtema.total").value(6))
                .andExpect(jsonPath("$.pildoras[1].libro").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.pildoras[1].portadaSvg").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.fin").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.porLeer").value(0))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Texto de prueba"))));
        mockMvc.perform(get("/api/conocimiento/match")).andExpect(status().isUnauthorized());
        pedir(get("/api/conocimiento/match?subtemaId=x")).andExpect(status().isBadRequest());
    }

    @Test
    void lasNuevasVanAlAzar() {
        List<Pildora> p = pildoras(uno, 1, 3);
        doAnswer(i -> {
            Collections.reverse(i.getArgument(0));
            return null;
        }).when(sorteo).barajar(anyList());

        assertEquals(List.of(id(p.get(2)), id(p.get(1)), id(p.get(0))), salen(match(null)));
    }

    @Test
    void soloLoAbiertoYElNivelDosSaleAlLeerUnTercio() {
        List<Pildora> p = pildoras(uno, 1, 6);
        Pildora dos = pildoras(uno, 2, 1).get(0);
        leer(p.get(0));
        // Con hueco para una más: la de nivel 2 no sale todavía.
        assertEquals(ids(p.subList(2, 6)), salen(match(null, id(p.get(1)))));

        leer(p.get(1));
        assertEquals(List.of(id(p.get(2)), id(p.get(3)), id(p.get(4)), id(p.get(5)), id(dos)), salen(match(null)));
    }

    @Test
    void loExcluidoNoSaleYSiEraLoUnicoNoEsUnFin() {
        List<Pildora> p = pildoras(uno, 1, 2);
        assertEquals(List.of(id(p.get(1))), salen(match(null, id(p.get(0)))));

        MatchDTO nada = match(null, id(p.get(0)), id(p.get(1)));
        assertEquals(List.of(), salen(nada));
        assertNull(nada.fin());
    }

    // --- Los subtemas elegidos ---

    @Test
    void loApagadoNoSaleSalvoQueSePidaSoloEse() {
        List<Pildora> p = pildoras(uno, 1, 1);
        Temario dos = subtema("Dos", 2);
        List<Pildora> apagadas = pildoras(dos, 1, 2);
        UsuarioTemario fila = new UsuarioTemario(usuario, dos);
        fila.setApagado(true);
        em.persist(fila);

        MatchDTO todos = match(null);
        assertEquals(ids(p), salen(todos));
        assertTrue(todos.hayMas());
        assertEquals(ids(apagadas), salen(match(dos.getTemarioId())));
    }

    // --- «No», y deshacer ---

    @Test
    void loApartadoVuelveAlFinalPrimeroLoDeHaceMasTiempo() throws Exception {
        List<Pildora> p = pildoras(uno, 1, 4);
        no(p.get(2)).andExpect(status().isOk());
        pasan(60);
        no(p.get(0)).andExpect(status().isOk());

        assertEquals(List.of(id(p.get(1)), id(p.get(3)), id(p.get(2)), id(p.get(0))), salen(match(null)));

        // Otra vez que no: pasa a ser la más reciente.
        pasan(60);
        no(p.get(2)).andExpect(status().isOk());
        assertEquals(List.of(id(p.get(1)), id(p.get(3)), id(p.get(0)), id(p.get(2))), salen(match(null)));
        assertEquals(2, fila(p.get(2)).getNumDescartes());

        // Deshacer la deja como si no la hubiera visto; repetirlo no cambia nada.
        for (int i = 0; i < 2; i++) {
            pedir(delete("/api/conocimiento/pildoras/" + id(p.get(0)) + "/descartar"))
                    .andExpect(status().isNoContent());
        }
        assertEquals(List.of(id(p.get(0)), id(p.get(1)), id(p.get(3)), id(p.get(2))), salen(match(null)));
        assertEquals(0, fila(p.get(0)).getNumDescartes());
    }

    @Test
    void apartarUnaPorLeerNoLaQuitaYPonerlaDosVecesTampocoCambiaNada() throws Exception {
        Pildora p = pildoras(uno, 1, 2).get(0);
        for (int i = 0; i < 2; i++) {
            pedir(post("/api/conocimiento/pildoras/" + id(p) + "/cola")).andExpect(status().isNoContent());
        }
        no(p).andExpect(status().isOk());

        assertEquals(EstadoPildora.EN_COLA, fila(p).getEstado());
        MatchDTO queda = match(null);
        assertEquals(1, queda.porLeer());
        assertEquals(1, queda.pildoras().size());
    }

    // --- Los finales ---

    @Test
    void losFinales() {
        assertEquals("SIN_PILDORAS", match(null).fin());

        List<Pildora> p = pildoras(uno, 1, 3);
        Pildora dos = pildoras(uno, 2, 1).get(0);
        assertNull(match(null).fin());

        for (Pildora x : p) porLeer(x);
        MatchDTO cerradas = match(null);
        assertEquals("CERRADAS", cerradas.fin());
        assertEquals(3, cerradas.porLeer());
        assertEquals("CERRADAS", match(uno.getTemarioId()).fin(), "también al mirar solo ese subtema");

        leer(p.get(0));
        porLeer(dos);
        assertEquals("POR_LEER", match(null).fin());
        assertEquals("SUBTEMA", match(uno.getTemarioId()).fin());
        assertEquals("SUBTEMA", match(987654321).fin(), "uno que ya no está");

        leer(p.get(1));
        leer(p.get(2));
        leer(dos);
        MatchDTO todo = match(null);
        assertEquals("TODO_LEIDO", todo.fin());
        assertEquals(0, todo.porLeer());
        assertEquals(false, todo.hayMas());

        Temario otro = subtema("Dos", 2);
        pildoras(otro, 1, 1);
        UsuarioTemario fila = new UsuarioTemario(usuario, otro);
        fila.setApagado(true);
        em.persist(fila);
        assertEquals("TODO_LEIDO", match(null).fin());
        assertEquals(true, match(null).hayMas());
    }

    // --- Lo «por leer» es suyo ---

    @Test
    void unaPorLeerSeAbreAunqueSuNivelSeCierreYUnaTapadaNo() throws Exception {
        pildoras(uno, 1, 6);
        List<Pildora> dos = pildoras(uno, 2, 2);
        porLeer(dos.get(0));

        pedir(get("/api/conocimiento/pildoras/" + id(dos.get(0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_COLA"))
                .andExpect(jsonPath("$.version").value(1));
        pedir(get("/api/conocimiento/pildoras/" + id(dos.get(1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("NIVEL_CERRADO"))
                .andExpect(jsonPath("$.faltan").value(2))
                .andExpect(jsonPath("$.mensaje").value(containsString(": 2.")));
        pedir(post("/api/conocimiento/pildoras/" + id(dos.get(1)) + "/cola")).andExpect(status().isConflict());
    }

    @Test
    void guardarUnaSinLeerLaDejaPorLeer() throws Exception {
        List<Pildora> p = pildoras(uno, 1, 3);
        leer(p.get(1));
        no(p.get(0));
        for (Pildora x : List.of(p.get(0), p.get(1))) {
            pedir(put("/api/conocimiento/pildoras/" + id(x) + "/guardar")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"guardar\":true}"))
                    .andExpect(status().isOk());
        }
        assertEquals(EstadoPildora.EN_COLA, fila(p.get(0)).getEstado());
        assertEquals(EstadoPildora.VISTA, fila(p.get(1)).getEstado(), "la leída no vuelve a por leer");
        assertEquals(1, match(null).porLeer());
    }

    @Test
    void alJuntarseLoPorLeerDelInvitadoSigueSiendoSuyo() {
        List<Pildora> p = pildoras(uno, 1, 2);
        Usuario invitado = nuevoUsuario();
        em.persist(new UsuarioPildora(invitado, p.get(0), EstadoPildora.EN_COLA, 0, LocalDateTime.of(2026, 11, 20, 9, 0)));
        em.persist(new UsuarioPildora(usuario, p.get(0), EstadoPildora.DESCARTADA, 1, LocalDateTime.of(2026, 11, 19, 9, 0)));
        em.persist(new UsuarioPildora(invitado, p.get(1), EstadoPildora.EN_COLA, 0, LocalDateTime.of(2026, 11, 20, 9, 0)));
        em.persist(new UsuarioPildora(usuario, p.get(1), EstadoPildora.LEIDA, 0, LocalDateTime.of(2026, 11, 19, 9, 0)));
        em.flush();
        em.clear();

        fusionador.fusionar(em.find(Usuario.class, invitado.getUsuarioId()),
                em.find(Usuario.class, usuario.getUsuarioId()));
        em.clear();

        assertEquals(EstadoPildora.EN_COLA, fila(p.get(0)).getEstado());
        assertEquals(LocalDateTime.of(2026, 11, 20, 9, 0), fila(p.get(0)).getFechaUltimaInteraccion());
        assertEquals(EstadoPildora.LEIDA, fila(p.get(1)).getEstado());
    }

    // --- ayudas ---

    private MatchDTO match(Integer subtemaId, Integer... excluir) {
        em.flush();
        em.clear();
        return matchService.siguientes(em.find(Usuario.class, usuario.getUsuarioId()), subtemaId, List.of(excluir));
    }

    private static List<Integer> salen(MatchDTO match) {
        return match.pildoras().stream().map(t -> t.pildora().id()).toList();
    }

    private static int id(Pildora p) {
        return p.getPildoraId();
    }

    private static List<Integer> ids(List<Pildora> pildoras) {
        return pildoras.stream().map(Pildora::getPildoraId).toList();
    }

    private void pasan(int segundos) {
        ahora = ahora.plusSeconds(segundos);
    }

    private ResultActions pedir(MockHttpServletRequestBuilder peticion) throws Exception {
        em.flush();
        em.clear();
        ResultActions r = mockMvc.perform(peticion.header("Authorization",
                "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail())));
        em.flush();
        em.clear();
        return r;
    }

    private ResultActions no(Pildora p) throws Exception {
        return pedir(post("/api/conocimiento/pildoras/" + id(p) + "/descartar"));
    }

    private void porLeer(Pildora p) {
        em.persist(new UsuarioPildora(em.find(Usuario.class, usuario.getUsuarioId()), em.find(Pildora.class, id(p)),
                EstadoPildora.EN_COLA, 0, LocalDateTime.of(2026, 11, 20, 10, 0)));
    }

    private void leer(Pildora p) {
        LocalDate dia = LocalDate.of(2026, 11, 20);
        em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), em.find(Pildora.class, id(p)),
                UUID.randomUUID(), dia, dia.atTime(12, 0)));
    }

    private UsuarioPildora fila(Pildora p) {
        return em.createQuery("SELECT up FROM UsuarioPildora up WHERE up.usuario.usuarioId = :u "
                        + "AND up.pildora.pildoraId = :p", UsuarioPildora.class)
                .setParameter("u", usuario.getUsuarioId()).setParameter("p", id(p)).getSingleResult();
    }

    private void fuente(Pildora p, String titulo, String autor, int orden) {
        Fuente fuente = new Fuente("fuente-mat-" + System.nanoTime(), TipoFuente.LIBRO, titulo, autor);
        em.persist(fuente);
        em.persist(new PildoraFuente(p, fuente, orden));
    }

    private Temario subtema(String titulo, int orden) {
        Temario t = new Temario("temario-mat-" + System.nanoTime(), em.find(Categoria.class, tema.getCategoriaId()),
                titulo, null, orden);
        em.persist(t);
        return t;
    }

    private List<Pildora> pildoras(Temario temario, int nivel, int cuantas) {
        List<Pildora> lista = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            contador++;
            Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-mat-" + System.nanoTime() + "-" + contador);
            p.setTemario(em.find(Temario.class, temario.getTemarioId()));
            p.setNivel(nivel);
            p.setOrdenTemario(contador);
            em.persist(p);
            em.persist(new PildoraCategoria(p, em.find(Categoria.class, tema.getCategoriaId()), true));
            lista.add(p);
        }
        return lista;
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Match");
        u.setUsername("test-mat-" + System.nanoTime());
        u.setEmail("test-mat-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.of(2026, 11, 1, 8, 0));
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
