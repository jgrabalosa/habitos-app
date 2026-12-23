package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.model.dto.BibliotecaDTO;
import com.norday.conocimiento.model.dto.BibliotecaDTO.Celda;
import com.norday.conocimiento.service.BibliotecaService;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La Biblioteca (T-370) contra Postgres de verdad: la colección entera, y las tapadas sin decir cuáles son. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BibliotecaConocimientoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private BibliotecaService bibliotecaService;

    // Los mismos espías que los demás tests de Conocimiento: comparten contexto.
    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Categoria tema;
    private Temario uno;
    private int contador;

    @BeforeEach
    void preparar() {
        usuario = nuevoUsuario();
        tema = new Categoria("TEMA_BIB_" + System.nanoTime(), "Tema de prueba", null, "#8C7BD6", null, 1);
        em.persist(tema);
        uno = subtema("Uno", 1);
    }

    @Test
    void lasTapadasVanAlFinalYNoDicenCualesSonNiEnElJson() throws Exception {
        List<Pildora> p = pildoras(uno, 1, 4, "Secreta");
        Pildora dos = pildoras(uno, 2, 1, "Secreta").get(0);
        p.get(1).setTitulo("La que espera");
        p.get(3).setTitulo("La leída");
        for (Pildora x : p) portada(x, "<svg id=\"dibujo-" + x.getTitulo() + "\"/>");
        porLeer(p.get(1), 1).setGuardada(true);
        leer(p.get(3));
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/conocimiento/biblioteca").header("Authorization",
                        "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail())))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Secreta"))))
                .andExpect(content().string(not(containsString("Gancho de prueba"))))
                .andExpect(jsonPath("$.porLeer[0]").value(id(p.get(1))))
                .andExpect(jsonPath("$.temas[0].nombre").value("Tema de prueba"))
                .andExpect(jsonPath("$.temas[0].color").value("#8C7BD6"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].titulo").value("Uno"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].elegido").value(true))
                .andExpect(jsonPath("$.temas[0].subtemas[0].leidas").value(1))
                .andExpect(jsonPath("$.temas[0].subtemas[0].total").value(5))
                .andExpect(jsonPath("$.temas[0].subtemas[0].medallas[0].cuarto").value(1))
                .andExpect(jsonPath("$.temas[0].subtemas[0].medallas[0].pildoras").value(2))
                .andExpect(jsonPath("$.temas[0].subtemas[0].medallas[0].conseguida").value(false))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras.length()").value(5))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[0].id").value(id(p.get(3))))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[0].estado").value("LEIDA"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[0].titulo").value("La leída"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[0].portadaSvg")
                        .value("<svg id=\"dibujo-La leída\"/>"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[1].estado").value("POR_LEER"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[1].guardada").value(true))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[1].version").value(1))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[2].id").value(id(p.get(0))))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[2].estado").value("TAPADA"))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[2].abierta").value(true))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[2].titulo").value(nullValue()))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[2].portadaSvg").value(nullValue()))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[4].id").value(id(dos)))
                .andExpect(jsonPath("$.temas[0].subtemas[0].pildoras[4].abierta").value(false));
        mockMvc.perform(get("/api/conocimiento/biblioteca")).andExpect(status().isUnauthorized());
    }

    @Test
    void porLeerVaDeLaMasRecienteALaMasAntigua() {
        List<Pildora> p = pildoras(uno, 1, 4, "P");
        porLeer(p.get(0), 2);
        porLeer(p.get(1), 5);
        porLeer(p.get(2), 1);
        porLeer(p.get(3), 9);
        leer(p.get(3));

        assertEquals(List.of(id(p.get(1)), id(p.get(0)), id(p.get(2))), biblioteca().porLeer());
    }

    @Test
    void lasMedallasSalenAlLlegarYNoSeQuitanAunqueCrezca() {
        List<Pildora> p = pildoras(uno, 1, 12, "P");
        for (int i = 0; i < 6; i++) leer(p.get(i));
        assertEquals(List.of(true, true, false, false), medallas());

        UsuarioTemario fila = new UsuarioTemario(usuario, uno);
        fila.setMedallas(2);
        em.persist(fila);
        pildoras(uno, 1, 12, "Más");
        assertEquals(List.of(true, true, false, false), medallas());
        assertEquals(List.of(6, 12, 18, 24), biblioteca().temas().get(0).subtemas().get(0).medallas().stream()
                .map(BibliotecaDTO.Medalla::pildoras).toList());
    }

    @Test
    void loLeidoSeQuedaAunqueSeApagueOSeRetire() {
        List<Pildora> p = pildoras(uno, 1, 3, "P");
        Temario dos = subtema("Dos", 2);
        Pildora sola = pildoras(dos, 1, 2, "Q").get(0);
        leer(p.get(0));
        leer(sola);
        UsuarioTemario fila = new UsuarioTemario(usuario, uno);
        fila.setApagado(true);
        em.persist(fila);
        UsuarioTemario deDos = new UsuarioTemario(usuario, dos);
        deDos.setMedallas(2);
        em.persist(deDos);
        em.flush();
        // Una de «Uno» y todo «Dos», fuera.
        em.find(Pildora.class, id(p.get(0))).setActiva(false);
        em.find(Temario.class, dos.getTemarioId()).setActivo(false);

        List<BibliotecaDTO.Subtema> subtemas = biblioteca().temas().get(0).subtemas();
        assertEquals(2, subtemas.size());
        BibliotecaDTO.Subtema a = subtemas.get(0);
        // Con el único encendido retirado, valen todos: «Uno» vuelve a salir en Match.
        assertTrue(a.elegido());
        assertFalse(a.retirado());
        assertEquals(List.of(0, 2), List.of(a.leidas(), a.total()), "la retirada no cuenta");
        assertEquals(List.of("LEIDA", "TAPADA", "TAPADA"), a.pildoras().stream().map(Celda::estado).toList());

        BibliotecaDTO.Subtema b = subtemas.get(1);
        assertTrue(b.retirado());
        assertFalse(b.elegido());
        assertEquals(List.of(1, 1), List.of(b.leidas(), b.total()));
        assertEquals(List.of(id(sola)), b.pildoras().stream().map(Celda::id).toList());
        assertEquals(List.of(true, true), b.medallas().stream().map(BibliotecaDTO.Medalla::conseguida).toList());
    }

    @Test
    void sinNadaPublicadoSaleVacia() {
        em.flush();
        assertEquals(new BibliotecaDTO(List.of(), List.of()), biblioteca());
        assertNull(em.createQuery("SELECT MAX(up.id) FROM UsuarioPildora up WHERE up.usuario.usuarioId = :u",
                Integer.class).setParameter("u", usuario.getUsuarioId()).getSingleResult());
    }

    // --- ayudas ---

    private BibliotecaDTO biblioteca() {
        em.flush();
        em.clear();
        return bibliotecaService.biblioteca(em.find(Usuario.class, usuario.getUsuarioId()));
    }

    private List<Boolean> medallas() {
        return biblioteca().temas().get(0).subtemas().get(0).medallas().stream()
                .map(BibliotecaDTO.Medalla::conseguida).toList();
    }

    private static int id(Pildora p) {
        return p.getPildoraId();
    }

    private UsuarioPildora porLeer(Pildora p, int dia) {
        UsuarioPildora fila = new UsuarioPildora(usuario, p, EstadoPildora.EN_COLA, 0,
                LocalDateTime.of(2026, 11, dia, 10, 0));
        em.persist(fila);
        return fila;
    }

    private void leer(Pildora p) {
        LocalDate dia = LocalDate.of(2026, 11, 20);
        em.persist(new LecturaPildora(usuario, p, UUID.randomUUID(), dia, dia.atTime(12, 0)));
    }

    private void portada(Pildora p, String svg) {
        PildoraTarjeta t = new PildoraTarjeta(p, 1, "Hola", TipoTarjeta.NORI_APERTURA);
        t.setVisualSvg(svg);
        em.persist(t);
    }

    private Temario subtema(String titulo, int orden) {
        Temario t = new Temario("temario-bib-" + System.nanoTime(), tema, titulo, null, orden);
        em.persist(t);
        return t;
    }

    private List<Pildora> pildoras(Temario temario, int nivel, int cuantas, String titulo) {
        List<Pildora> lista = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            contador++;
            Pildora p = new Pildora(titulo + " " + contador, "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-bib-" + System.nanoTime() + "-" + contador);
            p.setTemario(em.find(Temario.class, temario.getTemarioId()));
            p.setNivel(nivel);
            p.setOrdenTemario(contador);
            em.persist(p);
            lista.add(p);
        }
        return lista;
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Biblioteca");
        u.setUsername("test-bib-" + System.nanoTime());
        u.setEmail("test-bib-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.of(2026, 11, 1, 8, 0));
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }
}
