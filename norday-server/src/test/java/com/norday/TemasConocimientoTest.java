package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.repository.IUsuarioTemarioDAO;
import com.norday.conocimiento.service.FusionadorConocimiento;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.conocimiento.service.SubtemasService;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.ExportacionDatosService;
import com.norday.core.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * «Tus temas» (T-368) por HTTP contra Postgres de verdad: qué hay, qué está
 * encendido, y que lo de cada subtema se borra, se exporta y se junta.
 *
 * La base de los tests puede llevar contenido de otros: se miran los propios
 * por su id.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TemasConocimientoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private IUsuarioTemarioDAO usuarioTemarioDAO;
    @Autowired private SubtemasService subtemasService;
    @Autowired private FusionadorConocimiento fusionador;
    @Autowired private UsuarioService usuarioService;
    @Autowired private ExportacionDatosService exportacionDatosService;

    // Los mismos espías que los demás tests de Conocimiento: comparten contexto.
    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Categoria tema;
    private Temario uno;
    private Temario dos;
    private int contador;

    @BeforeEach
    void preparar() {
        usuario = nuevoUsuario("a");
        tema = new Categoria("TEMA_TEM_" + System.nanoTime(), "Tema de prueba", "De qué va", "#8C7BD6", "🏛", 1);
        em.persist(tema);
        uno = subtema("Uno", 1);
        dos = subtema("Dos", 2);
        for (int i = 0; i < 4; i++) pildora(uno, 1);
        pildora(uno, 2);
        pildora(dos, 1);
        em.flush();
        em.clear();
    }

    @Test
    void quienLlegaNuevoLosTieneTodosEncendidos() throws Exception {
        temas().andExpect(status().isOk())
                .andExpect(jsonPath("$.nuevo").value(true))
                .andExpect(jsonPath("$.retosActivos").value(false))
                .andExpect(jsonPath(de("nombre")).value("Tema de prueba"))
                .andExpect(jsonPath(de("color")).value("#8C7BD6"))
                .andExpect(jsonPath(de("subtemas.length()")).value(2))
                .andExpect(jsonPath(de("subtemas[0].titulo")).value("Uno"))
                .andExpect(jsonPath(de("subtemas[0].elegido")).value(true))
                .andExpect(jsonPath(de("subtemas[0].leidas")).value(0))
                // También la de nivel 2, que aún no le sale.
                .andExpect(jsonPath(de("subtemas[0].total")).value(5))
                .andExpect(jsonPath(de("subtemas[1].elegido")).value(true));
        assertEquals(List.of(), usuarioTemarioDAO.findByUsuario(usuario.getUsuarioId()), "mirar no crea filas");
    }

    @Test
    void seApagaUnoYElQueLlegaDespuesNaceEncendido() throws Exception {
        guardar("[" + uno.getTemarioId() + "]").andExpect(status().isOk())
                .andExpect(jsonPath("$.nuevo").value(false))
                .andExpect(jsonPath(de("subtemas[0].elegido")).value(false))
                .andExpect(jsonPath(de("subtemas[1].elegido")).value(true));
        // Otra vez, igual: ni una fila más.
        long filas = usuarioTemarioDAO.findByUsuario(usuario.getUsuarioId()).size();
        guardar("[" + uno.getTemarioId() + ", 987654321]").andExpect(status().isOk());
        assertEquals(filas, usuarioTemarioDAO.findByUsuario(usuario.getUsuarioId()).size());

        Temario tres = subtema("Tres", 3);
        pildora(tres, 1);
        em.flush();
        em.clear();
        temas().andExpect(jsonPath("$.nuevo").value(false))
                .andExpect(jsonPath(de("subtemas[0].elegido")).value(false))
                .andExpect(jsonPath(de("subtemas[2].titulo")).value("Tres"))
                .andExpect(jsonPath(de("subtemas[2].elegido")).value(true));

        guardar("[]").andExpect(jsonPath(de("subtemas[0].elegido")).value(true));
    }

    @Test
    void apagarlosTodosEsUn400YNoCambiaNada() throws Exception {
        guardar("[" + dos.getTemarioId() + "]").andExpect(status().isOk());
        String todos = subtemasService.de(usuario).stream().map(s -> String.valueOf(s.id())).toList().toString();

        guardar(todos).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("FALTA_UN_TEMA"))
                .andExpect(jsonPath("$.mensaje").value("Deja al menos un tema encendido."));
        temas().andExpect(jsonPath(de("subtemas[0].elegido")).value(true))
                .andExpect(jsonPath(de("subtemas[1].elegido")).value(false));
        for (String cuerpo : List.of("{}", "{\"apagados\":null}", "{\"apagados\":[null]}", "[]", "{\"apagados\":")) {
            mockMvc.perform(put("/api/conocimiento/temas").header("Authorization", token())
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        }
        mockMvc.perform(get("/api/conocimiento/temas")).andExpect(status().isUnauthorized());
    }

    @Test
    void siSeRetiranLosQueTeniaEncendidosValenLosDemas() {
        em.persist(apagado(uno));
        for (var s : subtemasService.de(usuario)) {
            if (s.id() != uno.getTemarioId() && s.id() != dos.getTemarioId()) em.persist(apagado(s.temario()));
        }
        em.find(Temario.class, dos.getTemarioId()).setActivo(false);
        em.flush();
        em.clear();

        assertTrue(subtemasService.de(usuario).stream().allMatch(SubtemasService.Subtema::elegido));
    }

    @Test
    void loAbiertoYLoGanadoNoSePierdeAunqueCrezca() {
        List<Pildora> suyas = em.createQuery("SELECT p FROM Pildora p WHERE p.temario = :t ORDER BY p.ordenTemario",
                Pildora.class).setParameter("t", uno).getResultList();
        // Dos de cuatro abren el nivel 2 (un tercio de 4 es 2); de cinco, una medalla.
        leer(suyas.get(0));
        leer(suyas.get(1));
        em.flush();
        assertEstado(2, 2, 1);

        UsuarioTemario fila = new UsuarioTemario(usuario, em.find(Temario.class, uno.getTemarioId()));
        fila.setNivelAbierto(3);
        fila.setMedallas(2);
        em.persist(fila);
        for (int i = 0; i < 12; i++) pildora(uno, 1);
        em.flush();
        em.clear();
        assertEstado(2, 3, 2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void seBorraSeExportaYSeJunta() {
        Usuario invitado = nuevoUsuario("b");
        // En «uno», los dos: manda lo elegido por la cuenta y se queda lo mejor. «Dos», solo el invitado.
        em.persist(fila(usuario, uno, true, 1, 3));
        em.persist(fila(invitado, uno, false, 2, 1));
        em.persist(fila(invitado, dos, true, 3, 4));
        em.flush();
        em.clear();

        fusionador.fusionar(em.find(Usuario.class, invitado.getUsuarioId()),
                em.find(Usuario.class, usuario.getUsuarioId()));
        em.flush();
        em.clear();

        Map<String, Object> datos = (Map<String, Object>)
                exportacionDatosService.exportar(usuario.getUsuarioId()).get("conocimiento");
        assertEquals(List.of(Map.of("titulo", "Uno", "apagado", true, "nivelAbierto", 2, "medallas", 3),
                Map.of("titulo", "Dos", "apagado", true, "nivelAbierto", 3, "medallas", 4)), datos.get("subtemas"));
        em.clear();

        usuarioService.eliminarCuenta(usuario.getUsuarioId());
        em.flush();
        assertEquals(0L, em.createQuery("SELECT COUNT(ut) FROM UsuarioTemario ut WHERE ut.usuario.usuarioId = :u",
                Long.class).setParameter("u", usuario.getUsuarioId()).getSingleResult());
    }

    @Test
    void laV54SeAplicaDosVeces() throws Exception {
        List<Pildora> suyas = em.createQuery("SELECT p FROM Pildora p WHERE p.temario = :t ORDER BY p.ordenTemario",
                Pildora.class).setParameter("t", uno).getResultList();
        leer(suyas.get(1));
        em.flush();
        sql("DROP TABLE usuario_temario");
        sql("ALTER TABLE lectura_pildora DROP COLUMN IF EXISTS medallas");
        sql("ALTER TABLE lectura_pildora DROP COLUMN IF EXISTS abrio_nivel");
        for (int i = 0; i < 3; i++) {
            sql("INSERT INTO usuario_pildora (usuario_id, pildora_id, estado, num_descartes, "
                    + "fecha_ultima_interaccion, guardada) VALUES (" + usuario.getUsuarioId() + ", "
                    + suyas.get(i).getPildoraId() + ", 'VISTA', 0, now(), " + (i < 2) + ")");
        }
        String v54 = new ClassPathResource("db/migration/V54__conocimiento_match_y_biblioteca.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (int i = 0; i < 2; i++) {
            em.unwrap(Session.class).doWork(c -> {
                try (var st = c.createStatement()) {
                    st.execute(v54);
                }
            });
        }
        // La guardada sin leer, por leer; la leída y la que no estaba guardada, como estaban.
        assertEquals("EN_COLA,VISTA,VISTA", texto("SELECT string_agg(estado, ',' ORDER BY pildora_id) "
                + "FROM usuario_pildora WHERE usuario_id = " + usuario.getUsuarioId()));
        sql("INSERT INTO usuario_temario (usuario_id, temario_id) VALUES (" + usuario.getUsuarioId() + ", "
                + uno.getTemarioId() + ")");
        assertEquals("false 1 0", texto("SELECT apagado || ' ' || nivel_abierto || ' ' || medallas "
                + "FROM usuario_temario WHERE usuario_id = " + usuario.getUsuarioId()));
        assertEquals("false", texto("SELECT abrio_nivel || '' FROM lectura_pildora WHERE medallas IS NULL "
                + "AND usuario_id = " + usuario.getUsuarioId()));
    }

    // --- ayudas ---

    private void assertEstado(int leidas, int nivel, int medallas) {
        SubtemasService.Subtema s = subtemasService.de(usuario).stream()
                .filter(x -> x.id() == uno.getTemarioId()).findFirst().orElseThrow();
        assertEquals(List.of(leidas, nivel, medallas), List.of(s.leidas(), s.nivel(), s.medallas()));
    }

    private UsuarioTemario apagado(Temario temario) {
        return fila(usuario, temario, true, 1, 0);
    }

    private UsuarioTemario fila(Usuario quien, Temario temario, boolean apagado, int nivel, int medallas) {
        UsuarioTemario fila = new UsuarioTemario(em.find(Usuario.class, quien.getUsuarioId()),
                em.find(Temario.class, temario.getTemarioId()));
        fila.setApagado(apagado);
        fila.setNivelAbierto(nivel);
        fila.setMedallas(medallas);
        return fila;
    }

    /** La ruta en el JSON dentro del tema de este test. */
    private String de(String campo) {
        return "$.temas[" + posicion() + "]." + campo;
    }

    private int posicion() {
        List<Integer> temas = subtemasService.de(usuario).stream()
                .map(s -> s.temario().getCategoria().getCategoriaId()).distinct().toList();
        return temas.indexOf(tema.getCategoriaId());
    }

    private ResultActions temas() throws Exception {
        return mockMvc.perform(get("/api/conocimiento/temas").header("Authorization", token()));
    }

    private ResultActions guardar(String apagados) throws Exception {
        ResultActions r = mockMvc.perform(put("/api/conocimiento/temas").header("Authorization", token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"apagados\":" + apagados + "}"));
        em.flush();
        em.clear();
        return r;
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
    }

    private void sql(String sentencia) {
        em.createNativeQuery(sentencia).executeUpdate();
    }

    private String texto(String consulta) {
        return em.createNativeQuery(consulta).getSingleResult().toString();
    }

    private void leer(Pildora p) {
        LocalDate dia = LocalDate.of(2026, 11, 20);
        em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), p, UUID.randomUUID(), dia,
                dia.atTime(12, 0)));
    }

    private Temario subtema(String titulo, int orden) {
        Temario t = new Temario("temario-tem-" + System.nanoTime(), em.find(Categoria.class, tema.getCategoriaId()),
                titulo, null, orden);
        em.persist(t);
        return t;
    }

    private void pildora(Temario temario, int nivel) {
        contador++;
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
        p.setCodigo("pildora-tem-" + System.nanoTime() + "-" + contador);
        p.setTemario(em.find(Temario.class, temario.getTemarioId()));
        p.setNivel(nivel);
        p.setOrdenTemario(contador);
        em.persist(p);
    }

    private Usuario nuevoUsuario(String marca) {
        Usuario u = new Usuario();
        u.setNombre("Test Temas");
        u.setUsername("test-tem-" + marca + System.nanoTime());
        u.setEmail("test-tem-" + marca + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.of(2026, 11, 1, 8, 0));
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
