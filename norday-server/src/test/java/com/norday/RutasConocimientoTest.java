package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioPildora;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Las rutas, el candado suave y el resumen de píldora (T-319) por HTTP contra Postgres de verdad. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RutasConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private MascotaService mascotaService;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Categoria rama;
    private Categoria otraRama;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
        doReturn(true).when(retos).activos();
        usuario = nuevoUsuario("a");
        String sufijo = String.valueOf(System.nanoTime());
        rama = new Categoria("RAMA_RUT_" + sufijo, "Rama de prueba", null, "#112233", "icono", 1);
        otraRama = new Categoria("RAMA_RUT_B_" + sufijo, "Otra rama", null, null, null, 2);
        em.persist(rama);
        em.persist(otraRama);
        ruta = temario("uno", rama, 1);
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        em.flush();
        em.clear();
    }

    // --- 1. La lista ---

    @Test
    void laListaDeUnaRamaSoloLleva_lasSuyas_enOrden_conSusCuentas() throws Exception {
        Temario segunda = temario("dos", rama, 2);
        Temario deOtraRama = temario("tres", otraRama, 1);
        Temario retirada = temario("retirada", rama, 3);
        retirada.setActivo(false);
        Temario vacia = temario("vacia", rama, 4);
        List<Pildora> a = pildoras(ruta, 1, 2);
        pildoras(segunda, 1, 1);
        pildoras(deOtraRama, 1, 1);
        pildoras(retirada, 1, 1);
        Pildora inactiva = pildora(vacia, 1);
        inactiva.setActiva(false);
        Pildora leidaSinContestar = a.get(1);
        reto(leidaSinContestar, true);
        em.flush();
        em.clear();

        hacer(a.get(0));
        leer(leidaSinContestar);
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/conocimiento/rutas?ramaId=" + rama.getCategoriaId()).header("Authorization", token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(ruta.getTemarioId()))
                .andExpect(jsonPath("$[0].ramaId").value(rama.getCategoriaId()))
                .andExpect(jsonPath("$[0].hechas").value(1))
                .andExpect(jsonPath("$[0].total").value(2))
                .andExpect(jsonPath("$[1].id").value(segunda.getTemarioId()))
                .andExpect(jsonPath("$[1].hechas").value(0))
                .andExpect(jsonPath("$[1].total").value(1));

        mockMvc.perform(get("/api/conocimiento/rutas").header("Authorization", token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + deOtraRama.getTemarioId() + ")].total").value(1))
                .andExpect(jsonPath("$[?(@.id==" + retirada.getTemarioId() + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id==" + vacia.getTemarioId() + ")]").isEmpty());
    }

    /** La portada de una ruta es la de su primera píldora con dibujo, en el orden de la ruta. */
    @Test
    void laPortadaDeLaRutaEsLaDeSuPrimeraPildoraConDibujo() throws Exception {
        Temario sinDibujos = temario("sin-dibujos", rama, 2);
        pildora(sinDibujos, 1);
        Pildora apagada = pildora(ruta, 1);
        apagada.setActiva(false);
        Pildora sinPortada = pildora(ruta, 1);
        // La de nivel 2 se crea antes: manda el nivel, no el id.
        Pildora deNivelDos = pildora(ruta, 2);
        Pildora primera = pildora(ruta, 1);
        tarjeta(apagada, 1, TipoTarjeta.NORI_APERTURA, "<svg id=\"apagada\"/>");
        tarjeta(sinPortada, 1, TipoTarjeta.NORI_APERTURA, null);
        tarjeta(sinPortada, 2, TipoTarjeta.CONTENIDO, "<svg id=\"de-dentro\"/>");
        tarjeta(deNivelDos, 1, TipoTarjeta.NORI_APERTURA, "<svg id=\"nivel-dos\"/>");
        tarjeta(primera, 1, TipoTarjeta.NORI_APERTURA, "<svg id=\"primera\"/>");
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/conocimiento/rutas?ramaId=" + rama.getCategoriaId()).header("Authorization", token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].portadaSvg").value("<svg id=\"primera\"/>"))
                .andExpect(jsonPath("$[1].portadaSvg").value(org.hamcrest.Matchers.nullValue()));
        pedirRuta(ruta.getTemarioId())
                .andExpect(jsonPath("$.portadaSvg").value("<svg id=\"primera\"/>"));
        pedirRuta(sinDibujos.getTemarioId())
                .andExpect(jsonPath("$.portadaSvg").value(org.hamcrest.Matchers.nullValue()));
    }

    // --- 2. El mapa ---

    @Test
    void elNivelDosSeAbreConTresDelUno() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 4);
        Pildora dos = pildora(ruta, 2);
        for (Pildora p : uno) reto(p, true);
        em.flush();
        em.clear();

        hacer(uno.get(0));
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hechas").value(1))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.niveles.length()").value(2))
                .andExpect(jsonPath("$.niveles[0].nivel").value(1))
                .andExpect(jsonPath("$.niveles[0].abierto").value(true))
                .andExpect(jsonPath("$.niveles[0].faltan").value(0))
                .andExpect(jsonPath("$.niveles[0].hechas").value(1))
                .andExpect(jsonPath("$.niveles[0].total").value(4))
                .andExpect(jsonPath("$.niveles[1].abierto").value(false))
                .andExpect(jsonPath("$.niveles[1].faltan").value(2))
                .andExpect(jsonPath("$.niveles[1].pildoras[0].id").value(dos.getPildoraId()))
                .andExpect(jsonPath("$.niveles[1].pildoras[0].estado").value("BLOQUEADA"));

        hacer(uno.get(1));
        hacer(uno.get(2));
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(jsonPath("$.niveles[1].abierto").value(true))
                .andExpect(jsonPath("$.niveles[1].faltan").value(0))
                .andExpect(jsonPath("$.niveles[1].pildoras[0].estado").value("NUEVA"));
    }

    // --- 3. Los cinco estados ---

    @Test
    void losCincoEstadosDelResumen() throws Exception {
        Pildora hecha = pildora(ruta, 1);
        Pildora faltaReto = pildora(ruta, 1);
        Pildora enCola = pildora(ruta, 1);
        Pildora nueva = pildora(ruta, 1);
        // Con siete de nivel 1 hacen falta tres leídas para abrir el 2.
        pildoras(ruta, 1, 3);
        Pildora bloqueada = pildora(ruta, 2);
        reto(hecha, true);
        reto(faltaReto, true);
        em.persist(new UsuarioPildora(em.find(Usuario.class, usuario.getUsuarioId()), enCola, EstadoPildora.EN_COLA, 0,
                LocalDateTime.of(2026, 11, 20, 10, 0)));
        em.flush();
        em.clear();

        hacer(hecha);
        leer(faltaReto);
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(jsonPath("$.niveles[0].pildoras[?(@.id==" + hecha.getPildoraId() + ")].estado")
                        .value("HECHA"))
                .andExpect(jsonPath("$.niveles[0].pildoras[?(@.id==" + faltaReto.getPildoraId() + ")].estado")
                        .value("FALTA_RETO"))
                .andExpect(jsonPath("$.niveles[0].pildoras[?(@.id==" + enCola.getPildoraId() + ")].estado")
                        .value("EN_COLA"))
                .andExpect(jsonPath("$.niveles[0].pildoras[?(@.id==" + nueva.getPildoraId() + ")].estado")
                        .value("NUEVA"))
                .andExpect(jsonPath("$.niveles[1].pildoras[?(@.id==" + bloqueada.getPildoraId() + ")].estado")
                        .value("BLOQUEADA"));
    }

    @Test
    void loLeidoYLoPorLeerDeUnNivelCerradoNoSeBloquean() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 3);
        Pildora dosHecha = pildora(ruta, 2);
        Pildora dosLeida = pildora(ruta, 2);
        Pildora dosEnCola = pildora(ruta, 2);
        reto(dosLeida, true);
        em.persist(new UsuarioPildora(em.find(Usuario.class, usuario.getUsuarioId()), dosEnCola, EstadoPildora.EN_COLA,
                0, LocalDateTime.of(2026, 11, 20, 10, 0)));
        em.flush();
        em.clear();

        // Se leyó el nivel 2 y luego el 1 recibió píldoras nuevas: el 2 está cerrado otra vez.
        leer(dosHecha);
        leer(dosLeida);
        hacer(uno.get(0));
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(jsonPath("$.niveles[1].abierto").value(false))
                .andExpect(jsonPath("$.niveles[1].pildoras[?(@.id==" + dosHecha.getPildoraId() + ")].estado")
                        .value("HECHA"))
                .andExpect(jsonPath("$.niveles[1].pildoras[?(@.id==" + dosLeida.getPildoraId() + ")].estado")
                        .value("FALTA_RETO"))
                .andExpect(jsonPath("$.niveles[1].pildoras[?(@.id==" + dosEnCola.getPildoraId() + ")].estado")
                        .value("EN_COLA"));
    }

    // --- 4. Guardada y sueltas ---

    @Test
    void guardadaVaAparteDelEstadoYUnaSueltaNoLlevaRuta() throws Exception {
        Pildora enRuta = pildora(ruta, 1);
        Pildora suelta = pildora(null, 1);
        em.persist(new PildoraCategoria(em.find(Pildora.class, suelta.getPildoraId()), em.find(Categoria.class, rama.getCategoriaId()), true));
        UsuarioPildora fila = new UsuarioPildora(em.find(Usuario.class, usuario.getUsuarioId()), enRuta,
                EstadoPildora.VISTA, 0, LocalDateTime.of(2026, 11, 20, 10, 0));
        fila.setGuardada(true);
        em.persist(fila);
        em.persist(new PildoraCategoria(enRuta, em.find(Categoria.class, rama.getCategoriaId()), true));
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(jsonPath("$.niveles[0].pildoras[0].guardada").value(true))
                .andExpect(jsonPath("$.niveles[0].pildoras[0].estado").value("NUEVA"))
                .andExpect(jsonPath("$.niveles[0].pildoras[0].gancho").value("Gancho de prueba"))
                .andExpect(jsonPath("$.niveles[0].pildoras[0].ruta.id").value(ruta.getTemarioId()))
                .andExpect(jsonPath("$.niveles[0].pildoras[0].ruta.titulo").value("Ruta de prueba"))
                .andExpect(jsonPath("$.niveles[0].pildoras[0].rama.id").value(rama.getCategoriaId()))
                .andExpect(jsonPath("$.niveles[0].pildoras[0].rama.color").value("#112233"));

        // Una suelta no sale en ninguna ruta, pero su resumen es el mismo con ruta null y su rama.
        var resumen = resumenSuelta(suelta);
        org.junit.jupiter.api.Assertions.assertNull(resumen.ruta());
        org.junit.jupiter.api.Assertions.assertEquals(rama.getCategoriaId(), resumen.rama().id());
        org.junit.jupiter.api.Assertions.assertEquals("NUEVA", resumen.estado());
        org.junit.jupiter.api.Assertions.assertFalse(resumen.guardada());
    }

    // --- 5. Sin contenido ---

    @Test
    void elJsonNoLlevaContenidoNiTarjetasNiLaCorrecta() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 2);
        reto(uno.get(0), true);
        em.flush();
        em.clear();
        hacer(uno.get(0));
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(content().string(not(containsString("contenido"))))
                .andExpect(content().string(not(containsString("tarjetas"))))
                .andExpect(content().string(not(containsString("correcta"))))
                .andExpect(content().string(not(containsString("Texto de prueba"))));
        mockMvc.perform(get("/api/conocimiento/rutas").header("Authorization", token()))
                .andExpect(content().string(not(containsString("contenido"))));
    }

    // --- 6. Otros usuarios, 404 y 401 ---

    @Test
    void loDeOtroUsuarioNoCambiaLoMio() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 3);
        pildora(ruta, 2);
        for (Pildora p : uno) reto(p, true);
        Usuario otro = nuevoUsuario("b");
        mascotaService.obtenerOCrear(otro.getUsuarioId());
        em.flush();
        em.clear();

        for (Pildora p : uno) hacerComo(otro, p);
        em.flush();
        em.clear();

        pedirRuta(ruta.getTemarioId())
                .andExpect(jsonPath("$.hechas").value(0))
                .andExpect(jsonPath("$.niveles[1].abierto").value(false))
                .andExpect(jsonPath("$.niveles[1].faltan").value(3));
    }

    @Test
    void unaRutaQueNoExisteOEstaRetiradaEsNoEncontradaYSinTokenEs401() throws Exception {
        Temario retirada = temario("retirada-2", rama, 9);
        retirada.setActivo(false);
        pildora(retirada, 1);
        em.flush();
        em.clear();

        pedirRuta(retirada.getTemarioId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
        pedirRuta(987654321)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
        mockMvc.perform(get("/api/conocimiento/rutas/" + ruta.getTemarioId())).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/conocimiento/rutas")).andExpect(status().isUnauthorized());
    }

    // --- ayudas ---

    private com.norday.conocimiento.model.dto.PildoraResumenDTO resumenSuelta(Pildora suelta) {
        return resumenService.resumen(em.find(Usuario.class, usuario.getUsuarioId()),
                em.find(Pildora.class, suelta.getPildoraId()));
    }

    @Autowired private com.norday.conocimiento.service.ResumenPildoraService resumenService;

    private ResultActions pedirRuta(int id) throws Exception {
        return mockMvc.perform(get("/api/conocimiento/rutas/" + id).header("Authorization", token()));
    }

    /** Leída y con el inmediato contestado (si lo tiene). */
    private void hacer(Pildora p) throws Exception {
        hacerComo(usuario, p);
    }

    private void hacerComo(Usuario quien, Pildora p) throws Exception {
        leerComo(quien, p);
        List<Integer> inmediatos = em.createQuery(
                "SELECT r.retoId FROM Reto r WHERE r.pildora.pildoraId = :p AND r.inmediato = true", Integer.class)
                .setParameter("p", p.getPildoraId()).getResultList();
        for (Integer retoId : inmediatos) {
            mockMvc.perform(post("/api/conocimiento/retos/" + retoId + "/respuestas")
                            .header("Authorization", token(quien))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"opcion\":1}"))
                    .andExpect(status().isCreated());
        }
    }

    private void leer(Pildora p) throws Exception {
        leerComo(usuario, p);
    }

    private void leerComo(Usuario quien, Pildora p) throws Exception {
        mockMvc.perform(post("/api/conocimiento/lecturas")
                        .header("Authorization", token(quien))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"pildoraId\":" + p.getPildoraId()
                                + ",\"leidaUtc\":\"2026-11-21T21:29:00Z\"}"))
                .andExpect(status().isCreated());
    }

    private String token() {
        return token(usuario);
    }

    private String token(Usuario quien) {
        return "Bearer " + jwtUtil.generateToken(quien.getUsuarioId(), quien.getEmail());
    }

    private Usuario nuevoUsuario(String marca) {
        Usuario u = new Usuario();
        u.setNombre("Test Rutas");
        u.setUsername("test-rut-" + marca + "-" + System.nanoTime());
        u.setEmail("test-rut-" + marca + "-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private Temario temario(String marca, Categoria deRama, int orden) {
        Temario t = new Temario("temario-rut-" + marca + "-" + System.nanoTime(), deRama, "Ruta de prueba", null,
                orden);
        em.persist(t);
        return t;
    }

    private List<Pildora> pildoras(Temario deRuta, int nivel, int cuantas) {
        return java.util.stream.IntStream.range(0, cuantas).mapToObj(i -> pildora(deRuta, nivel)).toList();
    }

    private Pildora pildora(Temario deRuta, int nivel) {
        contador++;
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
        p.setCodigo("pildora-rut-" + System.nanoTime() + "-" + contador);
        p.setTemario(deRuta);
        p.setNivel(nivel);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    private void tarjeta(Pildora p, int orden, TipoTarjeta tipo, String svg) {
        PildoraTarjeta t = new PildoraTarjeta(p, orden, "Texto de prueba", tipo);
        t.setVisualSvg(svg);
        em.persist(t);
    }

    private Reto reto(Pildora p, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-r", p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
        return reto;
    }
}
