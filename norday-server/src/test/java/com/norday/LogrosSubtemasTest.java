package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.conocimiento.config.LogrosSubtemasInitializer;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.LogrosSubtemas;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.FusionadorDatosUsuario;
import com.norday.gamificacion.model.Logro;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Las medallas de los subtemas como logros (T-387), contra Postgres de verdad:
 * el catálogo sale del contenido, se conceden con la lectura y una sola vez, y
 * salen en la Biblioteca y en las series de Logros con el nombre del subtema.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LogrosSubtemasTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private ObjectMapper json;
    @Autowired private MascotaService mascotaService;
    @Autowired private LogrosSubtemas logros;
    @Autowired private LogrosSubtemasInitializer alArrancar;
    @Autowired private List<FusionadorDatosUsuario> fusionadores;

    @MockitoSpyBean private RelojConocimiento reloj;
    // El mismo par de espías que los demás tests de Conocimiento: comparten contexto.
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Categoria rama;
    private Temario farolas;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(Instant.parse("2026-11-21T21:30:00Z")).when(reloj).ahora();
        usuario = nuevoUsuario();
        rama = new Categoria("RAMA_MED_" + System.nanoTime(), "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        farolas = subtema("Farolas");
        em.flush();
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
    }

    // --- el catálogo ---

    @Test
    void cadaSubtemaTieneSusCuatroLogrosYRepetirNoCambiaNada() {
        pildoras(farolas, 1, 10);
        alDia();

        assertEquals(List.of(
                "BRONCE 3 Farolas · Bronce | Lee un cuarto de la colección. | 50 Facil | true",
                "PLATA 5 Farolas · Plata | Lee la mitad de la colección. | 100 Medio | true",
                "ORO 8 Farolas · Oro | Lee tres cuartos de la colección. | 250 Dificil | true",
                "DIAMANTE 10 Farolas · Diamante | Completa la colección. | 250 Dificil | true"), catalogo(farolas));
        List<Integer> ids = ids(farolas);

        alDia();
        assertEquals(ids, ids(farolas), "son los mismos, no otros cuatro");
        Logro bronce = logro(farolas, 1);
        assertEquals("conocimiento", bronce.getOrigenApp());
        assertEquals(LogrosSubtemas.serie(farolas.getTemarioId()), bronce.getSerie());
    }

    @Test
    void siElSubtemaCreceOCambiaDeNombreSusLogrosVanDetras() {
        pildoras(farolas, 1, 4);
        alDia();
        List<Integer> ids = ids(farolas);

        pildoras(farolas, 2, 8);
        em.find(Temario.class, farolas.getTemarioId()).setTitulo("Faroles");
        alDia();

        assertEquals(List.of("BRONCE 3 Faroles · Bronce", "PLATA 6 Faroles · Plata", "ORO 9 Faroles · Oro",
                "DIAMANTE 12 Faroles · Diamante"), catalogo(farolas).stream().map(l -> l.split(" \\|")[0]).toList());
        assertEquals(ids, ids(farolas));
    }

    @Test
    void unTituloLarguisimoCabeYConDosPildorasSoloHayDosMedallas() {
        em.find(Temario.class, farolas.getTemarioId()).setTitulo("Farola ".repeat(17).strip());
        pildoras(farolas, 1, 2);
        alDia();

        assertEquals(2, catalogo(farolas).size());
        assertTrue(logro(farolas, 4).getNombre().endsWith("… · Diamante"), logro(farolas, 4).getNombre());
        assertTrue(logro(farolas, 4).getNombre().length() <= 100);
        assertNull(logro(farolas, 1));
    }

    @Test
    void unSubtemaRetiradoDejaDeOfrecerLosSuyosYLosGanadosSeQuedan() throws Exception {
        List<Integer> p = pildoras(farolas, 1, 4);
        alDia();
        leer(UUID.randomUUID().toString(), p.get(0));

        em.find(Temario.class, farolas.getTemarioId()).setActivo(false);
        alDia();
        assertTrue(catalogo(farolas).stream().allMatch(l -> l.endsWith("false")));
        assertEquals(List.of("BRONCE"), ganados(usuario));

        // Y si vuelve, los mismos.
        em.find(Temario.class, farolas.getTemarioId()).setActivo(true);
        alDia();
        assertTrue(catalogo(farolas).stream().allMatch(l -> l.endsWith("true")));
    }

    // --- al leer ---

    @Test
    void cadaMedallaDaSuLogroUnaVezYUnReintentoContestaLoMismo() throws Exception {
        List<Integer> p = pildoras(farolas, 1, 4);
        alDia();
        String serie = LogrosSubtemas.serie(farolas.getTemarioId());

        String clave = UUID.randomUUID().toString();
        JsonNode r = leer(clave, p.get(0));
        assertEquals("[1]", r.get("medallas").toString());
        assertEquals("[\"" + serie + "_BRONCE\"]", r.get("logrosMedallas").toString());
        List<String> todos = textos(r.at("/premio/logros"));
        assertEquals(serie + "_BRONCE", todos.get(todos.size() - 1), "detrás de los demás");
        assertEquals(1, todos.stream().filter(c -> c.startsWith(serie)).count());

        JsonNode otra = leer(clave, p.get(0));
        assertEquals(r.get("premio"), otra.get("premio"));
        assertEquals(r.get("logrosMedallas"), otra.get("logrosMedallas"));

        // Releerla no da nada; las otras tres, las otras tres medallas.
        assertEquals("[]", leer(UUID.randomUUID().toString(), p.get(0)).get("logrosMedallas").toString());
        for (int i = 1; i < 4; i++) {
            leer(UUID.randomUUID().toString(), p.get(i));
        }
        assertEquals(List.of("BRONCE", "PLATA", "ORO", "DIAMANTE"), ganados(usuario));
        assertEquals(List.of(50, 100, 250, 250), cobrado(serie), "cada una se paga una vez");
    }

    @Test
    void laBibliotecaDiceQueLogroEsCadaMedalla() throws Exception {
        pildoras(farolas, 1, 4);
        alDia();

        List<String> codigos = new ArrayList<>();
        for (JsonNode tema : pedir(get("/api/conocimiento/biblioteca"))) {
            for (JsonNode subtema : tema.isArray() ? tema : json.createArrayNode()) {
                for (JsonNode s : subtema.path("subtemas")) {
                    if (s.get("id").asInt() == farolas.getTemarioId()) {
                        s.get("medallas").forEach(m -> codigos.add(m.get("logro").asText()));
                    }
                }
            }
        }
        String serie = LogrosSubtemas.serie(farolas.getTemarioId());
        assertEquals(List.of(serie + "_BRONCE", serie + "_PLATA", serie + "_ORO", serie + "_DIAMANTE"), codigos);
    }

    @Test
    void enLogrosElSubtemaEsUnaSerieConSuNombre() throws Exception {
        List<Integer> p = pildoras(farolas, 1, 12);
        alDia();
        for (int i = 0; i < 4; i++) {
            leer(UUID.randomUUID().toString(), p.get(i));
        }

        JsonNode serie = null;
        JsonNode dias = null;
        for (JsonNode s : pedir(get("/api/gamificacion/logros/progreso/" + usuario.getUsuarioId()))) {
            if (s.get("serie").asText().equals(LogrosSubtemas.serie(farolas.getTemarioId()))) serie = s;
            if (s.get("serie").asText().equals("CONO_DIAS")) dias = s;
        }
        assertEquals("Farolas", serie.get("nombre").asText());
        assertEquals(4, serie.get("valor").asInt());
        assertEquals("BRONCE", serie.get("medalla").asText());
        assertEquals(6, serie.at("/siguiente/escalon").asInt());
        assertEquals(2, serie.at("/siguiente/faltan").asInt());
        assertTrue(dias.get("nombre").isNull(), "las de siempre las nombra la app");
    }

    // --- quien ya tenía medallas ---

    @Test
    void alArrancarQuienYaTeniaMedallasRecibeSusLogros() {
        List<Integer> p = pildoras(farolas, 1, 4);
        lectura(usuario, p.get(0));
        lectura(usuario, p.get(1));
        UsuarioTemario fila = new UsuarioTemario(em.find(Usuario.class, usuario.getUsuarioId()),
                em.find(Temario.class, farolas.getTemarioId()));
        fila.setMedallas(2);
        em.persist(fila);
        em.flush();
        assertEquals(List.of(), ganados(usuario));

        alArrancar.run();
        assertEquals(List.of("BRONCE", "PLATA"), ganados(usuario));

        // En el siguiente arranque ya no hay nada que dar.
        alArrancar.run();
        assertEquals(List.of("BRONCE", "PLATA"), ganados(usuario));
    }

    @Test
    void alJuntarseUnInvitadoYUnaCuentaCadaMedallaQuedaUnaVez() throws Exception {
        List<Integer> p = pildoras(farolas, 1, 4);
        alDia();
        leer(UUID.randomUUID().toString(), p.get(0));
        Usuario cuenta = usuario;
        usuario = nuevoUsuario();
        em.flush();
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        leer(UUID.randomUUID().toString(), p.get(0));
        leer(UUID.randomUUID().toString(), p.get(1));
        Usuario invitado = usuario;
        assertEquals(List.of("BRONCE", "PLATA"), ganados(invitado));

        for (FusionadorDatosUsuario fusionador : fusionadores) {
            fusionador.fusionar(em.find(Usuario.class, invitado.getUsuarioId()),
                    em.find(Usuario.class, cuenta.getUsuarioId()));
        }
        em.flush();
        em.clear();
        assertEquals(List.of("BRONCE", "PLATA"), ganados(cuenta));

        // Entre los dos llevan 2 de 4; la tercera da la suya y no repite.
        usuario = cuenta;
        JsonNode r = leer(UUID.randomUUID().toString(), p.get(2));
        assertEquals("[3]", r.get("medallas").toString());
        assertEquals(List.of("BRONCE", "PLATA", "ORO"), ganados(cuenta));
        assertFalse(r.get("premio").get("logros").toString().contains("_PLATA"));
    }

    // --- ayudas ---

    private void alDia() {
        em.flush();
        em.clear();
        logros.ponerCatalogoAlDia();
        em.flush();
        em.clear();
    }

    private Logro logro(Temario temario, int cuarto) {
        return em.createQuery("SELECT l FROM Logro l WHERE l.codigo = :c", Logro.class)
                .setParameter("c", LogrosSubtemas.codigo(temario.getTemarioId(), cuarto))
                .getResultStream().findFirst().orElse(null);
    }

    private List<Logro> logrosDe(Temario temario) {
        return em.createQuery("SELECT l FROM Logro l WHERE l.serie = :s ORDER BY l.escalon", Logro.class)
                .setParameter("s", LogrosSubtemas.serie(temario.getTemarioId())).getResultList();
    }

    private List<String> catalogo(Temario temario) {
        return logrosDe(temario).stream().map(l -> l.getMedalla() + " " + l.getEscalon() + " " + l.getNombre()
                + " | " + l.getDescripcion() + " | " + l.getPuntos() + " " + l.getNivel() + " | " + l.isActivo()).toList();
    }

    private List<Integer> ids(Temario temario) {
        return logrosDe(temario).stream().map(Logro::getLogroId).toList();
    }

    /** Las medallas de «farolas» que tiene como logro, de menor a mayor. */
    private List<String> ganados(Usuario quien) {
        em.flush();
        return em.createQuery("SELECT ul.logro.medalla FROM UsuarioLogro ul WHERE ul.usuario.usuarioId = :u "
                        + "AND ul.logro.serie = :s ORDER BY ul.logro.escalon", String.class)
                .setParameter("u", quien.getUsuarioId())
                .setParameter("s", LogrosSubtemas.serie(farolas.getTemarioId())).getResultList();
    }

    /** Lo que le han pagado las medallas de esa serie, por orden. */
    private List<Integer> cobrado(String serie) {
        return em.createQuery("SELECT m.cantidad FROM UsuarioMoneda m, Logro l WHERE m.usuario.usuarioId = :u "
                        + "AND m.origen = 'LOGRO' AND m.referenciaId = l.logroId AND l.serie = :s "
                        + "ORDER BY m.movimientoId", Integer.class)
                .setParameter("u", usuario.getUsuarioId()).setParameter("s", serie)
                .getResultList();
    }

    private static List<String> textos(JsonNode lista) {
        List<String> textos = new ArrayList<>();
        lista.forEach(n -> textos.add(n.asText()));
        return textos;
    }

    private JsonNode leer(String clave, int pildoraId) throws Exception {
        return pedir(post("/api/conocimiento/lecturas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clave\":\"" + clave + "\",\"pildoraId\":" + pildoraId
                        + ",\"leidaUtc\":\"2026-11-21T21:29:00Z\"}"));
    }

    private JsonNode pedir(MockHttpServletRequestBuilder peticion) throws Exception {
        em.flush();
        em.clear();
        String respuesta = mockMvc.perform(peticion
                        .header("X-Norday-App", "conocimiento")
                        .header("Authorization", "Bearer "
                                + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail())))
                .andReturn().getResponse().getContentAsString();
        em.flush();
        em.clear();
        return json.readTree(respuesta);
    }

    private void lectura(Usuario quien, int pildoraId) {
        LocalDate dia = LocalDate.of(2026, 11, 20);
        em.persist(new LecturaPildora(quien, em.find(Pildora.class, pildoraId), UUID.randomUUID(), dia,
                dia.atTime(12, 0)));
    }

    private Temario subtema(String titulo) {
        Temario temario = new Temario("temario-med-" + System.nanoTime(), rama, titulo, null, 1);
        em.persist(temario);
        return temario;
    }

    private List<Integer> pildoras(Temario temario, int nivel, int cuantas) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            contador++;
            Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-med-" + System.nanoTime() + "-" + contador);
            p.setTemario(em.find(Temario.class, temario.getTemarioId()));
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
        u.setNombre("Test Medallas");
        u.setUsername("test-med-" + System.nanoTime());
        u.setEmail("test-med-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.of(2026, 11, 1, 8, 0));
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
