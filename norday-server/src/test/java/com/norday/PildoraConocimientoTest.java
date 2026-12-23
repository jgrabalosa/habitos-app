package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPreferenciaCategoria;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoFuente;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioCategoriaPreferencia;
import com.norday.conocimiento.model.UsuarioReto;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Abrir una píldora con el candado y el freno, «Para leer», guardar y la
 * biblioteca (T-320) por HTTP contra Postgres de verdad.
 *
 * «Ahora» es el 21-nov-2026 a las 21:30Z (las 22:30 en Madrid); el día de hoy
 * empieza en Madrid a las 23:00Z del 20.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PildoraConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");
    private static final LocalDateTime INICIO_HOY = LocalDateTime.of(2026, 11, 20, 23, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private MascotaService mascotaService;

    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private Usuario usuario;
    private Categoria rama;
    private Temario ruta;
    private int contador;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
        doReturn(true).when(retos).activos();
        usuario = nuevoUsuario();
        String sufijo = String.valueOf(System.nanoTime());
        rama = new Categoria("RAMA_PIL_" + sufijo, "Rama de prueba", null, null, null, 1);
        em.persist(rama);
        ruta = new Temario("temario-pil-" + sufijo, rama, "Ruta de prueba", null, 1);
        em.persist(ruta);
        em.persist(new UsuarioCategoriaPreferencia(usuario, rama, EstadoPreferenciaCategoria.QUIERE,
                LocalDateTime.of(2026, 11, 1, 8, 0)));
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        em.flush();
        em.clear();
    }

    // --- 1. Abrir una nueva ---

    @Test
    void abrirUnaNuevaDaTodoElContenidoSinEscribirNada() throws Exception {
        Pildora p = pildora(ruta, 1);
        tarjeta(p, 1, TipoTarjeta.NORI_APERTURA, "<svg id=\"portada\"/>", "{\"v\":\"5.7\"}");
        tarjeta(p, 2, TipoTarjeta.PREGUNTA, null, null);
        tarjeta(p, 3, TipoTarjeta.CONTENIDO, "<svg id=\"dibujo\"/>", null);
        tarjeta(p, 4, TipoTarjeta.FINAL, null, null);
        tarjeta(p, 5, TipoTarjeta.NORI_CIERRE, null, null);
        Fuente fuente = new Fuente("fuente-pil-" + System.nanoTime(), TipoFuente.LIBRO, "Un libro de prueba", "Autora de prueba");
        fuente.setAnio(1980);
        em.persist(fuente);
        em.persist(new PildoraFuente(p, fuente, 1));
        em.persist(new PildoraAutor(p, "Autora de prueba", 1));
        Reto inmediato = reto(p, "inm", true);
        em.flush();
        em.clear();

        abrir(p)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(p.getPildoraId()))
                .andExpect(jsonPath("$.estado").value("NUEVA"))
                .andExpect(jsonPath("$.guardada").value(false))
                .andExpect(jsonPath("$.leida").value(false))
                .andExpect(jsonPath("$.tipo").value("CONCEPTO"))
                .andExpect(jsonPath("$.tarjetas.length()").value(5))
                .andExpect(jsonPath("$.tarjetas[0].orden").value(1))
                .andExpect(jsonPath("$.tarjetas[0].tipo").value("NORI_APERTURA"))
                .andExpect(jsonPath("$.tarjetas[0].visualSvg").value("<svg id=\"portada\"/>"))
                .andExpect(jsonPath("$.tarjetas[0].visualAnimado").value("{\"v\":\"5.7\"}"))
                .andExpect(jsonPath("$.tarjetas[1].tipo").value("PREGUNTA"))
                .andExpect(jsonPath("$.tarjetas[2].visualSvg").value("<svg id=\"dibujo\"/>"))
                .andExpect(jsonPath("$.tarjetas[4].tipo").value("NORI_CIERRE"))
                .andExpect(content().string(containsString("\"visualSvg\":null")))
                .andExpect(content().string(containsString("\"visualAnimado\":null")))
                .andExpect(jsonPath("$.fuentes.length()").value(1))
                .andExpect(jsonPath("$.fuentes[0].titulo").value("Un libro de prueba"))
                .andExpect(jsonPath("$.fuentes[0].anio").value(1980))
                .andExpect(jsonPath("$.fuentes[0].tipo").value("LIBRO"))
                .andExpect(jsonPath("$.autores[0]").value("Autora de prueba"))
                .andExpect(jsonPath("$.retoInmediato.id").value(inmediato.getRetoId()))
                .andExpect(jsonPath("$.retoInmediato.opciones.length()").value(3))
                .andExpect(jsonPath("$.retoInmediato.correcta").doesNotExist())
                .andExpect(jsonPath("$.retoInmediato.explicacion").doesNotExist());

        assertEquals(0, filasUsuarioPildora(), "abrir no crea fila en usuario_pildora");
        assertEquals(0, lecturas(), "abrir no crea lectura");
    }

    @Test
    void unaPildoraSinTarjetasNiRetoSeAbreIgual() throws Exception {
        Pildora p = pildora(ruta, 1);
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isOk())
                .andExpect(jsonPath("$.tarjetas.length()").value(0))
                .andExpect(jsonPath("$.retoInmediato").doesNotExist());
    }

    // --- 2. El freno ---

    @Test
    void conCincoAtrasadosNoSeAbreUnaNuevaYElCuerpoNoLlevaElContenido() throws Exception {
        Pildora p = pildora(ruta, 1);
        tarjeta(p, 1, TipoTarjeta.CONTENIDO, null, null);
        atrasados(5, 0);
        usoDeSobra();
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("BANDEJA_LLENA"))
                .andExpect(jsonPath("$.pendientes").value(5))
                .andExpect(jsonPath("$.limite").value(5))
                .andExpect(jsonPath("$.faltan").value(1))
                .andExpect(jsonPath("$.mensaje").value(containsString("Contesta 1 y")))
                .andExpect(jsonPath("$.tarjetas").doesNotExist());
    }

    @Test
    void conTreceAtrasadosPendientesSonOchoYFaltanCuatro() throws Exception {
        Pildora p = pildora(ruta, 1);
        atrasados(13, 0);
        usoDeSobra();
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("BANDEJA_LLENA"))
                .andExpect(jsonPath("$.pendientes").value(8))
                .andExpect(jsonPath("$.faltan").value(4))
                .andExpect(jsonPath("$.mensaje").value(containsString("Contesta 4 y")));
    }

    @Test
    void losDeHoyNoCuentanParaElFreno() throws Exception {
        Pildora p = pildora(ruta, 1);
        atrasados(4, 6);
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isOk());
    }

    @Test
    void unInmediatoAtrasadoNoCuentaParaElFreno() throws Exception {
        Pildora p = pildora(ruta, 1);
        atrasados(4, 0);
        Pildora otra = pildora(ruta, 1);
        repaso(reto(otra, "inm", true), INICIO_HOY.minusDays(1));
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isOk());
    }

    @Test
    void unaYaLeidaSeAbreAunqueFrene() throws Exception {
        Pildora p = pildora(ruta, 1);
        em.flush();
        em.clear();
        leer(p);
        atrasados(6, 0);
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isOk()).andExpect(jsonPath("$.leida").value(true));
    }

    @Test
    void contestarUnoDeCincoQuitaElFreno() throws Exception {
        Pildora p = pildora(ruta, 1);
        List<UsuarioReto> repasos = atrasados(5, 0);
        usoDeSobra();
        em.flush();
        em.clear();
        abrir(p).andExpect(status().isConflict());

        mockMvc.perform(post("/api/conocimiento/retos/" + repasos.get(0).getReto().getRetoId() + "/respuestas")
                        .header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"opcion\":1}"))
                .andExpect(status().isCreated());

        abrir(p).andExpect(status().isOk());
    }

    @Test
    void laPrimeraNuevaDelDiaSeAbreSiempreYLaSegundaFrena() throws Exception {
        Pildora primera = pildora(ruta, 1);
        Pildora segunda = pildora(ruta, 1);
        atrasados(5, 0);
        usoEn(4, 3, 2, 1);
        em.flush();
        em.clear();

        abrir(primera).andExpect(status().isOk());
        leer(primera);
        em.flush();
        em.clear();

        abrir(segunda).andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("BANDEJA_LLENA"))
                .andExpect(jsonPath("$.faltan").value(1));
        abrir(primera).andExpect(status().isOk()).andExpect(jsonPath("$.leida").value(true));
    }

    // --- 3. Guardar no abre ---

    @Test
    void guardadaSinLeerYConElFrenoPuestoSigueSiendo409() throws Exception {
        Pildora p = pildora(ruta, 1);
        atrasados(5, 0);
        usoDeSobra();
        em.flush();
        em.clear();

        guardar(p, true).andExpect(status().isOk());
        em.flush();
        em.clear();

        abrir(p).andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("BANDEJA_LLENA"));
    }

    // --- 4. El candado ---

    @Test
    void unaDeUnNivelCerradoEs409YElCandadoManda_sobreElFreno() throws Exception {
        pildoras(ruta, 1, 4);
        Pildora dos = pildora(ruta, 2);
        em.flush();
        em.clear();

        abrir(dos).andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("NIVEL_CERRADO"))
                .andExpect(jsonPath("$.faltan").value(2));

        atrasados(5, 0);
        em.flush();
        em.clear();
        abrir(dos).andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("NIVEL_CERRADO"))
                .andExpect(jsonPath("$.faltan").value(2));

        mockMvc.perform(post("/api/conocimiento/pildoras/" + dos.getPildoraId() + "/cola")
                        .header("Authorization", token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.motivo").value("NIVEL_CERRADO"));
    }

    @Test
    void unaDeNivelCerradoYaLeidaSeAbreYUnaSueltaDeNivelDosTambien() throws Exception {
        pildoras(ruta, 1, 4);
        Pildora dos = pildora(ruta, 2);
        Pildora suelta = pildora(null, 2);
        em.flush();
        em.clear();
        leer(dos);
        em.flush();
        em.clear();

        abrir(dos).andExpect(status().isOk()).andExpect(jsonPath("$.leida").value(true));
        abrir(suelta).andExpect(status().isOk());
    }

    // --- 5. Retirada y que no existe ---

    @Test
    void unaRetiradaSoloSeAbreSiSeHaLeido() throws Exception {
        Pildora sinLeer = pildora(ruta, 1);
        Pildora leida = pildora(ruta, 1);
        em.flush();
        em.clear();
        leer(leida);
        em.flush();
        em.clear();
        em.find(Pildora.class, sinLeer.getPildoraId()).setActiva(false);
        em.find(Pildora.class, leida.getPildoraId()).setActiva(false);
        em.flush();
        em.clear();

        abrir(sinLeer).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
        abrir(leida).andExpect(status().isOk());
    }

    @Test
    void unaQueNoExisteEs404() throws Exception {
        mockMvc.perform(get("/api/conocimiento/pildoras/987654321").header("Authorization", token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("NO_ENCONTRADO"));
        mockMvc.perform(get("/api/conocimiento/pildoras/987654321")).andExpect(status().isUnauthorized());
    }

    // --- 6. Para leer ---

    @Test
    void laColaVaPorOrdenDeLlegadaYGuardarNoCambiaElPuesto() throws Exception {
        Pildora a = pildora(ruta, 1);
        Pildora b = pildora(ruta, 1);
        enRama(a);
        enRama(b);
        em.flush();
        em.clear();

        cola(a).andExpect(status().isNoContent());
        doReturn(AHORA.plusSeconds(10)).when(reloj).ahora();
        cola(b).andExpect(status().isNoContent());
        doReturn(AHORA.plusSeconds(60)).when(reloj).ahora();
        guardar(a, true).andExpect(status().isOk());

        mockMvc.perform(get("/api/conocimiento/cola").header("Authorization", token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(a.getPildoraId()))
                .andExpect(jsonPath("$[0].estado").value("EN_COLA"))
                .andExpect(jsonPath("$[0].guardada").value(true))
                .andExpect(jsonPath("$[1].id").value(b.getPildoraId()));
    }

    @Test
    void ponerEnColaDosVecesSumaLaAfinidadUnaVez() throws Exception {
        Pildora a = pildora(ruta, 1);
        enRama(a);
        em.flush();
        em.clear();

        cola(a).andExpect(status().isNoContent());
        cola(a).andExpect(status().isNoContent());

        assertEquals(1.0, afinidad(), 0.0001);
        assertEquals(1, filasUsuarioPildora());
    }

    @Test
    void quitarDeColaLaDescartaYQuitarUnaQueNoEstabaNoHaceNada() throws Exception {
        Pildora a = pildora(ruta, 1);
        Pildora nunca = pildora(ruta, 1);
        em.flush();
        em.clear();
        cola(a).andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/conocimiento/pildoras/" + a.getPildoraId() + "/cola")
                        .header("Authorization", token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/conocimiento/pildoras/" + nunca.getPildoraId() + "/cola")
                        .header("Authorization", token()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/conocimiento/cola").header("Authorization", token()))
                .andExpect(jsonPath("$.length()").value(0));
        assertEquals(1, em.createQuery("SELECT up.numDescartes FROM UsuarioPildora up "
                        + "WHERE up.usuario.usuarioId = :u AND up.pildora.pildoraId = :p", Integer.class)
                .setParameter("u", usuario.getUsuarioId()).setParameter("p", a.getPildoraId())
                .getSingleResult());
        assertEquals(1, filasUsuarioPildora(), "quitar una que no estaba no crea fila");
    }

    @Test
    void unaLeidaNoEntraNiSaleDeLaCola() throws Exception {
        Pildora leida = pildora(ruta, 1);
        em.flush();
        em.clear();
        leer(leida);
        em.flush();
        em.clear();

        cola(leida).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/conocimiento/cola").header("Authorization", token()))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(delete("/api/conocimiento/pildoras/" + leida.getPildoraId() + "/cola")
                        .header("Authorization", token()))
                .andExpect(status().isNoContent());
        abrir(leida).andExpect(jsonPath("$.leida").value(true));
    }

    // --- 7. Guardar y la biblioteca ---

    @Test
    void guardarSinLeerYDesguardarYLaBibliotecaConCadaFiltro() throws Exception {
        Pildora guardada = pildora(ruta, 1);
        Pildora leida = pildora(ruta, 1);
        em.flush();
        em.clear();
        leer(leida);
        em.flush();
        em.clear();

        guardar(guardada, true).andExpect(status().isOk());
        guardar(guardada, true).andExpect(status().isOk());

        coleccion("estado=GUARDADA").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(guardada.getPildoraId()))
                .andExpect(jsonPath("$[0].guardada").value(true))
                .andExpect(jsonPath("$[0].estado").value("EN_COLA"));
        coleccion("estado=LEIDA")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(leida.getPildoraId()));
        coleccion("")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].id").value(hasItem(guardada.getPildoraId())))
                .andExpect(jsonPath("$[*].id").value(hasItem(leida.getPildoraId())));
        coleccion("estado=X").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));

        guardar(guardada, false).andExpect(status().isOk());
        guardar(guardada, false).andExpect(status().isOk());
        coleccion("estado=GUARDADA").andExpect(jsonPath("$.length()").value(0));
    }

    // --- 8. El match ---

    @Test
    void siguienteSoloDaUnaQuePuedaLeerYConElFrenoPuestoSigueDandola() throws Exception {
        Pildora abierta = pildora(ruta, 1);
        Pildora leida = pildora(ruta, 1);
        Pildora cerrada = pildora(ruta, 2);
        enRama(abierta);
        enRama(leida);
        enRama(cerrada);
        // Con cuatro de nivel 1, una leída no abre el 2.
        pildoras(ruta, 1, 2);
        tarjeta(abierta, 1, TipoTarjeta.NORI_APERTURA, "<svg id=\"portada\"/>", null);
        em.flush();
        em.clear();
        leer(leida);
        em.flush();
        em.clear();

        siguiente().andExpect(status().isOk())
                .andExpect(jsonPath("$.hayContenido").value(true))
                .andExpect(jsonPath("$.pildora.id").value(abierta.getPildoraId()))
                .andExpect(jsonPath("$.pildora.gancho").value("Gancho de prueba"))
                .andExpect(jsonPath("$.portadaSvg").value("<svg id=\"portada\"/>"));

        atrasados(6, 0);
        em.flush();
        em.clear();
        siguiente().andExpect(jsonPath("$.pildora.id").value(abierta.getPildoraId()));

        cola(abierta).andExpect(status().isNoContent());
        siguiente().andExpect(jsonPath("$.hayContenido").value(false))
                .andExpect(content().string(containsString("\"pildora\":null")));
    }

    @Test
    void laPortadaEsNullYEstaPresenteSiLaAperturaNoLlevaDibujo() throws Exception {
        Pildora p = pildora(ruta, 1);
        enRama(p);
        tarjeta(p, 1, TipoTarjeta.NORI_APERTURA, null, null);
        tarjeta(p, 2, TipoTarjeta.CONTENIDO, "<svg id=\"dibujo\"/>", null);
        em.flush();
        em.clear();

        siguiente().andExpect(jsonPath("$.pildora.id").value(p.getPildoraId()))
                .andExpect(content().string(containsString("\"portadaSvg\":null")))
                .andExpect(content().string(not(containsString("dibujo"))));
    }

    // --- 9. Valorar y match ---

    @Test
    void valorarSinLeerEs400YLeidaEs200() throws Exception {
        Pildora p = pildora(ruta, 1);
        em.flush();
        em.clear();

        valorar(p).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.motivo").value("PETICION_INVALIDA"));
        leer(p);
        valorar(p).andExpect(status().isOk());
    }

    @Test
    void elMatchComoEndpointYaNoExiste() throws Exception {
        Pildora p = pildora(ruta, 1);
        em.flush();
        em.clear();

        mockMvc.perform(post("/api/conocimiento/pildoras/" + p.getPildoraId() + "/match")
                        .header("Authorization", token()))
                .andExpect(status().isNotFound());
    }

    // --- ayudas ---

    private ResultActions abrir(Pildora p) throws Exception {
        return mockMvc.perform(get("/api/conocimiento/pildoras/" + p.getPildoraId())
                .header("Authorization", token()));
    }

    private ResultActions siguiente() throws Exception {
        return mockMvc.perform(get("/api/conocimiento/pildoras/siguiente").header("Authorization", token()));
    }

    private ResultActions cola(Pildora p) throws Exception {
        return mockMvc.perform(post("/api/conocimiento/pildoras/" + p.getPildoraId() + "/cola")
                .header("Authorization", token()));
    }

    private ResultActions guardar(Pildora p, boolean guardar) throws Exception {
        return mockMvc.perform(put("/api/conocimiento/pildoras/" + p.getPildoraId() + "/guardar")
                .header("Authorization", token())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"guardar\":" + guardar + "}"));
    }

    private ResultActions valorar(Pildora p) throws Exception {
        return mockMvc.perform(post("/api/conocimiento/pildoras/" + p.getPildoraId() + "/valoracion")
                .header("Authorization", token())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"puntuacion\":4}"));
    }

    private ResultActions coleccion(String consulta) throws Exception {
        return mockMvc.perform(get("/api/conocimiento/pildoras/coleccion?" + consulta)
                .header("Authorization", token()));
    }

    private void leer(Pildora p) throws Exception {
        mockMvc.perform(post("/api/conocimiento/lecturas")
                        .header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"pildoraId\":" + p.getPildoraId()
                                + ",\"leidaUtc\":\"2026-11-21T21:29:00Z\"}"))
                .andExpect(status().isCreated());
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail());
    }

    private long filasUsuarioPildora() {
        return em.createQuery("SELECT COUNT(up) FROM UsuarioPildora up WHERE up.usuario.usuarioId = :u", Long.class)
                .setParameter("u", usuario.getUsuarioId()).getSingleResult();
    }

    private long lecturas() {
        return em.createQuery("SELECT COUNT(l) FROM LecturaPildora l WHERE l.usuario.usuarioId = :u", Long.class)
                .setParameter("u", usuario.getUsuarioId()).getSingleResult();
    }

    private double afinidad() {
        return em.createQuery("SELECT c.puntuacionAfinidad FROM UsuarioCategoriaPreferencia c "
                        + "WHERE c.usuario.usuarioId = :u AND c.categoria.categoriaId = :c", Double.class)
                .setParameter("u", usuario.getUsuarioId()).setParameter("c", rama.getCategoriaId())
                .getSingleResult();
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Pildora");
        u.setUsername("test-pil-" + System.nanoTime());
        u.setEmail("test-pil-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private List<Pildora> pildoras(Temario deRuta, int nivel, int cuantas) {
        return java.util.stream.IntStream.range(0, cuantas).mapToObj(i -> pildora(deRuta, nivel)).toList();
    }

    /** {@code deRuta} null: una suelta. */
    private Pildora pildora(Temario deRuta, int nivel) {
        contador++;
        Pildora p = new Pildora("Píldora de prueba " + contador, "Gancho de prueba", "Texto de prueba",
                null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
        p.setCodigo("pildora-pil-" + System.nanoTime() + "-" + contador);
        p.setTemario(deRuta);
        p.setNivel(nivel);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    /**
     * Lo que hace falta para que el freno actúe: cuatro píldoras aparte, sin
     * retos, leídas por primera vez hace 3 días, hace 2, ayer y hoy.
     */
    private void usoDeSobra() {
        usoEn(3, 2, 1, 0);
    }

    private void usoEn(int... haceDias) {
        for (int hace : haceDias) {
            LocalDate dia = LocalDate.of(2026, 11, 21).minusDays(hace);
            em.persist(new LecturaPildora(em.find(Usuario.class, usuario.getUsuarioId()), pildora(null, 1),
                    UUID.randomUUID(), dia, dia.atTime(12, 0)));
        }
    }

    private void enRama(Pildora p) {
        em.persist(new PildoraCategoria(p, rama, true));
    }

    private void tarjeta(Pildora p, int orden, TipoTarjeta tipo, String svg, String animado) {
        PildoraTarjeta t = new PildoraTarjeta(p, orden, "Texto de la tarjeta " + orden, tipo);
        t.setVisualSvg(svg);
        t.setVisualAnimado(animado);
        em.persist(t);
    }

    private Reto reto(Pildora p, String marca, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
        return reto;
    }

    private UsuarioReto repaso(Reto reto, LocalDateTime venceEn) {
        UsuarioReto repaso = new UsuarioReto(em.find(Usuario.class, usuario.getUsuarioId()), reto, venceEn);
        em.persist(repaso);
        return repaso;
    }

    /** {@code atrasados} vencidos antes de hoy y {@code deHoy} que vencen hoy, de otra píldora. */
    private List<UsuarioReto> atrasados(int atrasados, int deHoy) {
        Pildora relleno = pildora(ruta, 1);
        List<UsuarioReto> repasos = new java.util.ArrayList<>();
        for (int i = 0; i < atrasados; i++) {
            repasos.add(repaso(reto(relleno, "t" + i, false), INICIO_HOY.minusDays(1).plusMinutes(i)));
        }
        for (int i = 0; i < deHoy; i++) {
            repasos.add(repaso(reto(relleno, "h" + i, false), INICIO_HOY.plusHours(1).plusMinutes(i)));
        }
        return repasos;
    }
}
