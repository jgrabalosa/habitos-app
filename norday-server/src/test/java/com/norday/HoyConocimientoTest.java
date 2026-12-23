package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.EstadoPreferenciaCategoria;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioCategoriaPreferencia;
import com.norday.conocimiento.model.UsuarioPildora;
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

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/conocimiento/hoy (T-321) por HTTP contra Postgres de verdad. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HoyConocimientoTest {

    private static final Instant AHORA = Instant.parse("2026-11-21T21:30:00Z");
    /** Madrid, la zona del usuario de prueba: 22:30 del 21. */
    private static final LocalDate HOY = LocalDate.of(2026, 11, 21);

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
    private int minuto;

    @BeforeEach
    void preparar() {
        doReturn(AHORA).when(reloj).ahora();
        doReturn(true).when(retos).activos();
        usuario = nuevoUsuario("a");
        String sufijo = String.valueOf(System.nanoTime());
        rama = new Categoria("RAMA_HOY_" + sufijo, "Rama de prueba", null, "#E07A5F", "icono", 1);
        em.persist(rama);
        ruta = temario("uno", 1);
        mascotaService.obtenerOCrear(usuario.getUsuarioId());
        em.flush();
        em.clear();
    }

    // --- 1. Usuario nuevo ---

    @Test
    void usuarioNuevoConUnaRamaEnSi_recibeUnaNuevaDeNivelUnoYLaPortada() throws Exception {
        Pildora nueva = pildora(null, 1);
        principal(nueva);
        PildoraTarjeta apertura = new PildoraTarjeta(nueva, 1, "Apertura de prueba", TipoTarjeta.NORI_APERTURA);
        apertura.setVisualSvg("<svg id=\"portada-prueba\"/>");
        em.persist(apertura);
        quiereLaRama();
        em.flush();
        em.clear();

        pedir()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.motivo").value("NUEVA"))
                .andExpect(jsonPath("$.siguiente.id").value(nueva.getPildoraId()))
                .andExpect(jsonPath("$.siguiente.nivel").value(1))
                .andExpect(jsonPath("$.siguiente.estado").value("NUEVA"))
                .andExpect(jsonPath("$.siguiente.rama.color").value("#E07A5F"))
                .andExpect(jsonPath("$.portadaSvg").value("<svg id=\"portada-prueba\"/>"))
                .andExpect(jsonPath("$.racha.dias").value(0))
                .andExpect(jsonPath("$.racha.hoyCuenta").value(false))
                .andExpect(jsonPath("$.racha.protectores").value(0))
                .andExpect(jsonPath("$.racha.protegidaAyer").value(false))
                .andExpect(jsonPath("$.racha.mejor").doesNotExist())
                .andExpect(jsonPath("$", hasKey("rutaEnCurso")))
                .andExpect(jsonPath("$.rutaEnCurso").value(nullValue()))
                .andExpect(jsonPath("$.hechasHoy").value(0))
                .andExpect(jsonPath("$.bandeja.pendientes").value(0))
                .andExpect(jsonPath("$.bandeja.limite").value(8))
                .andExpect(jsonPath("$.bandeja.faltan").value(0));
    }

    @Test
    void sinNingunaRamaEnSi_losTresCamposSalenNulosPeroPresentes() throws Exception {
        principal(pildora(null, 1));
        em.flush();
        em.clear();

        pedir()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasKey("siguiente")))
                .andExpect(jsonPath("$", hasKey("portadaSvg")))
                .andExpect(jsonPath("$", hasKey("motivo")))
                .andExpect(jsonPath("$.siguiente").value(nullValue()))
                .andExpect(jsonPath("$.portadaSvg").value(nullValue()))
                .andExpect(jsonPath("$.motivo").value(nullValue()));
    }

    // --- 2. Falta el reto ---

    @Test
    void leidaSinContestar_mandaSobreLaColaYLaRuta_yConDosLaMasAntigua() throws Exception {
        List<Pildora> deRuta = pildoras(ruta, 1, 3);
        Pildora reciente = deRuta.get(0);
        Pildora antigua = deRuta.get(1);
        Pildora enCola = pildora(null, 1);
        reto(reciente, true);
        reto(antigua, true);
        encolar(enCola, LocalDateTime.of(2026, 11, 1, 10, 0));
        em.flush();
        em.clear();

        leerEn(reciente, HOY, LocalDateTime.of(2026, 11, 21, 10, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("FALTA_RETO"))
                .andExpect(jsonPath("$.siguiente.id").value(reciente.getPildoraId()))
                .andExpect(jsonPath("$.siguiente.estado").value("FALTA_RETO"));

        leerEn(antigua, HOY.minusDays(1), LocalDateTime.of(2026, 11, 20, 9, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("FALTA_RETO"))
                .andExpect(jsonPath("$.siguiente.id").value(antigua.getPildoraId()));
    }

    // --- 3. La ruta ---

    @Test
    void rutaEmpezada_siguePorSuOrden_yElNivelDosCerradoNuncaSale() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 3);
        Pildora dos = pildora(ruta, 2);
        for (Pildora p : uno) reto(p, true);
        em.flush();
        em.clear();

        hacerEn(uno.get(0), HOY.minusDays(1));
        hacerEn(uno.get(1), HOY.minusDays(1));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("RUTA"))
                .andExpect(jsonPath("$.siguiente.id").value(uno.get(2).getPildoraId()))
                .andExpect(jsonPath("$.rutaEnCurso.id").value(ruta.getTemarioId()))
                .andExpect(jsonPath("$.rutaEnCurso.titulo").value("Ruta de prueba"))
                .andExpect(jsonPath("$.rutaEnCurso.hechas").value(2))
                .andExpect(jsonPath("$.rutaEnCurso.total").value(4));

        hacerEn(uno.get(2), HOY);
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("RUTA"))
                .andExpect(jsonPath("$.siguiente.id").value(dos.getPildoraId()))
                .andExpect(jsonPath("$.rutaEnCurso.hechas").value(3));
    }

    // --- 4. Dos rutas ---

    @Test
    void conDosRutasEmpezadas_mandaLaDeLaLecturaMasReciente_ySiEstaEnteraLaOtra() throws Exception {
        Temario otra = temario("otra", 2);
        List<Pildora> a = pildoras(ruta, 1, 2);
        List<Pildora> b = pildoras(otra, 1, 2);
        for (Pildora p : a) reto(p, true);
        for (Pildora p : b) reto(p, true);
        em.flush();
        em.clear();

        hacerEn(b.get(0), HOY.minusDays(2));
        hacerEn(a.get(0), HOY.minusDays(1));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.rutaEnCurso.id").value(ruta.getTemarioId()))
                .andExpect(jsonPath("$.siguiente.id").value(a.get(1).getPildoraId()));

        hacerEn(a.get(1), HOY);
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.rutaEnCurso.id").value(otra.getTemarioId()))
                .andExpect(jsonPath("$.rutaEnCurso.hechas").value(1))
                .andExpect(jsonPath("$.siguiente.id").value(b.get(1).getPildoraId()))
                .andExpect(jsonPath("$.motivo").value("RUTA"));
    }

    // --- 5. La cola ---

    @Test
    void sinRutaEnCurso_laColaSaltaLaPrimeraSiEstaEnUnNivelCerrado() throws Exception {
        Pildora cerrada = pildora(ruta, 2);
        pildora(ruta, 1);
        Pildora abierta = pildora(null, 1);
        encolar(cerrada, LocalDateTime.of(2026, 11, 1, 10, 0));
        encolar(abierta, LocalDateTime.of(2026, 11, 2, 10, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("COLA"))
                .andExpect(jsonPath("$.siguiente.id").value(abierta.getPildoraId()))
                .andExpect(jsonPath("$.siguiente.estado").value("EN_COLA"))
                .andExpect(jsonPath("$.rutaEnCurso").value(nullValue()));
    }

    @Test
    void conRutaEmpezadaYAlgoEnLaCola_mandaLaCola_yLaRutaSigueEnCurso() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 3);
        for (Pildora p : uno) reto(p, true);
        Pildora enCola = pildora(null, 1);
        encolar(enCola, LocalDateTime.of(2026, 11, 1, 10, 0));
        em.flush();
        em.clear();

        hacerEn(uno.get(0), HOY.minusDays(1));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("COLA"))
                .andExpect(jsonPath("$.siguiente.id").value(enCola.getPildoraId()))
                .andExpect(jsonPath("$.rutaEnCurso.id").value(ruta.getTemarioId()))
                .andExpect(jsonPath("$.rutaEnCurso.hechas").value(1))
                .andExpect(jsonPath("$.rutaEnCurso.total").value(3));
    }

    @Test
    void conRutaEmpezadaYLaUnicaDeLaColaEnUnNivelCerrado_mandaLaRuta() throws Exception {
        List<Pildora> uno = pildoras(ruta, 1, 4);
        for (Pildora p : uno) reto(p, true);
        Pildora cerrada = pildora(ruta, 2);
        encolar(cerrada, LocalDateTime.of(2026, 11, 1, 10, 0));
        em.flush();
        em.clear();

        hacerEn(uno.get(0), HOY.minusDays(1));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.motivo").value("RUTA"))
                .andExpect(jsonPath("$.siguiente.id").value(uno.get(1).getPildoraId()))
                .andExpect(jsonPath("$.rutaEnCurso.id").value(ruta.getTemarioId()));
    }

    // --- 6. La racha y la zona ---

    @Test
    void laRachaSaleDeLaZonaDelUsuario() throws Exception {
        Pildora p = pildora(null, 1);
        usuarioConZona("Pacific/Auckland");
        em.flush();
        em.clear();

        // 21:29Z del 21 es ya el 22 en Auckland, que es también «hoy» allí.
        mockMvc.perform(post("/api/conocimiento/lecturas")
                        .header("Authorization", token(usuario))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clave\":\"" + UUID.randomUUID() + "\",\"pildoraId\":" + p.getPildoraId()
                                + ",\"leidaUtc\":\"2026-11-21T21:29:00Z\"}"))
                .andExpect(status().isCreated());
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.racha.dias").value(1))
                .andExpect(jsonPath("$.racha.hoyCuenta").value(true));
    }

    @Test
    void unaLecturaDeAyerYUnaRespuestaDeHoy_sonDos() throws Exception {
        Pildora a = pildora(null, 1);
        Pildora b = pildora(null, 1);
        Reto reto = reto(b, true);
        em.flush();
        em.clear();

        leerEn(a, HOY.minusDays(1), LocalDateTime.of(2026, 11, 20, 12, 0));
        contestarEn(reto, HOY, LocalDateTime.of(2026, 11, 21, 12, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.racha.dias").value(2))
                .andExpect(jsonPath("$.racha.hoyCuenta").value(true));
    }

    @Test
    void tresDiasSeguidosAyerNadaYHoyNada_laProtegeUnProtector() throws Exception {
        Pildora p = pildora(null, 1);
        em.flush();
        em.clear();

        for (int atras = 2; atras <= 4; atras++) {
            leerEn(p, HOY.minusDays(atras), LocalDateTime.of(2026, 11, 21 - atras, 12, 0));
        }
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.racha.dias").value(3))
                .andExpect(jsonPath("$.racha.hoyCuenta").value(false))
                .andExpect(jsonPath("$.racha.protectores").value(0))
                .andExpect(jsonPath("$.racha.protegidaAyer").value(true));
    }

    // --- 7. hechasHoy ---

    @Test
    void hechasHoyCuentaLaPrimeraRespuestaDeHoy_yNoLasRepeticionesNiLoDeOtros() throws Exception {
        Pildora nueva = pildora(null, 1);
        Pildora deAyer = pildora(null, 1);
        Reto retoNueva = reto(nueva, true);
        Reto retoDeAyer = reto(deAyer, true);
        Usuario otro = nuevoUsuario("b");
        em.flush();
        em.clear();

        hacerComoEn(otro, nueva, HOY);
        hacerEn(deAyer, HOY.minusDays(1));
        em.flush();
        em.clear();

        pedir().andExpect(jsonPath("$.hechasHoy").value(0)).andExpect(jsonPath("$.racha.dias").value(1));

        // Releer y volver a contestar la de ayer no suma.
        leerEn(deAyer, HOY, LocalDateTime.of(2026, 11, 21, 8, 0));
        contestarEn(retoDeAyer, HOY, LocalDateTime.of(2026, 11, 21, 8, 1));
        em.flush();
        em.clear();
        pedir().andExpect(jsonPath("$.hechasHoy").value(0));

        hacerEn(nueva, HOY);
        em.flush();
        em.clear();
        pedir().andExpect(jsonPath("$.hechasHoy").value(1));

        // Releerla y contestarla otra vez hoy tampoco suma.
        leerEn(nueva, HOY, LocalDateTime.of(2026, 11, 21, 18, 0));
        contestarEn(retoNueva, HOY, LocalDateTime.of(2026, 11, 21, 18, 1));
        em.flush();
        em.clear();
        pedir().andExpect(jsonPath("$.hechasHoy").value(1));
    }

    // --- 8. La bandeja ---

    @Test
    void conSeisAtrasados_faltanDos_yLaSiguienteSigueSaliendo() throws Exception {
        Pildora nueva = pildora(null, 1);
        principal(nueva);
        quiereLaRama();
        vencidos(6, LocalDateTime.of(2026, 11, 19, 10, 0));
        usoDeSobra();
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.bandeja.pendientes").value(6))
                .andExpect(jsonPath("$.bandeja.limite").value(8))
                .andExpect(jsonPath("$.bandeja.faltan").value(2))
                .andExpect(jsonPath("$.siguiente.id").value(nueva.getPildoraId()));
    }

    @Test
    void conVeinteVencidos_pendientesSonOcho_yNingunoCambiaDeFecha_yLlamarDosVecesNoEscribe() throws Exception {
        vencidos(20, LocalDateTime.of(2026, 11, 19, 10, 0));
        encolar(pildora(null, 1), LocalDateTime.of(2026, 11, 1, 10, 0));
        usoDeSobra();
        em.flush();
        em.clear();

        String antes = estadoDeLasFilas();

        pedir()
                .andExpect(jsonPath("$.bandeja.pendientes").value(8))
                .andExpect(jsonPath("$.bandeja.faltan").value(4))
                .andExpect(jsonPath("$.bandeja.primero.pildoraId").isNumber());
        pedir().andExpect(jsonPath("$.bandeja.pendientes").value(8));

        em.flush();
        em.clear();
        assertEquals(antes, estadoDeLasFilas());
    }

    // --- 8b. El primer reto (T-345) ---

    @Test
    void sinVencidos_primeroEsNuloYEstaPresente() throws Exception {
        pedir()
                .andExpect(jsonPath("$.bandeja", hasKey("primero")))
                .andExpect(jsonPath("$.bandeja.primero").value(nullValue()));
    }

    @Test
    void conDosVencidos_primeroEsElMasAntiguo_yEsElMismoQueLaBandeja() throws Exception {
        Pildora antigua = pildora(null, 1);
        Pildora reciente = pildora(null, 1);
        principal(antigua);
        PildoraTarjeta apertura = new PildoraTarjeta(antigua, 1, "Apertura de prueba", TipoTarjeta.NORI_APERTURA);
        apertura.setVisualSvg("<svg id=\"portada-reto\"/>");
        em.persist(apertura);
        vencidoDe(reciente, usuario, LocalDateTime.of(2026, 11, 20, 10, 0));
        vencidoDe(antigua, usuario, LocalDateTime.of(2026, 11, 19, 10, 0));
        leerEn(antigua, HOY.minusDays(2), LocalDateTime.of(2026, 11, 19, 9, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.bandeja.pendientes").value(2))
                .andExpect(jsonPath("$.bandeja.primero.pildoraId").value(antigua.getPildoraId()))
                .andExpect(jsonPath("$.bandeja.primero.titulo").value(antigua.getTitulo()))
                .andExpect(jsonPath("$.bandeja.primero.leidaEl").value("2026-11-19"))
                .andExpect(jsonPath("$.bandeja.primero.rama.codigo").value(rama.getCodigo()))
                .andExpect(jsonPath("$.bandeja.primero.portadaSvg").value("<svg id=\"portada-reto\"/>"))
                .andExpect(jsonPath("$.bandeja.primero.enunciado").doesNotExist())
                .andExpect(jsonPath("$.bandeja.primero.opciones").doesNotExist())
                .andExpect(jsonPath("$.bandeja.primero.indiceCorrecta").doesNotExist());

        mockMvc.perform(get("/api/conocimiento/bandeja").header("Authorization", token(usuario)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retos[0].pildora.id").value(antigua.getPildoraId()));
    }

    @Test
    void sinDibujo_portadaSvgEsNula_yElRestoSale() throws Exception {
        Pildora p = pildora(null, 1);
        principal(p);
        vencidoDe(p, usuario, LocalDateTime.of(2026, 11, 19, 10, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.bandeja.primero.pildoraId").value(p.getPildoraId()))
                .andExpect(jsonPath("$.bandeja.primero.titulo").value(p.getTitulo()))
                .andExpect(jsonPath("$.bandeja.primero.leidaEl").value(nullValue()))
                .andExpect(jsonPath("$.bandeja.primero.rama.codigo").value(rama.getCodigo()))
                .andExpect(jsonPath("$.bandeja.primero", hasKey("portadaSvg")))
                .andExpect(jsonPath("$.bandeja.primero.portadaSvg").value(nullValue()));
    }

    @Test
    void elVencidoDeOtroUsuarioNoSale() throws Exception {
        Usuario otro = nuevoUsuario("c");
        Pildora p = pildora(null, 1);
        vencidoDe(p, otro, LocalDateTime.of(2026, 11, 19, 10, 0));
        em.flush();
        em.clear();

        pedir()
                .andExpect(jsonPath("$.bandeja.pendientes").value(0))
                .andExpect(jsonPath("$.bandeja.primero").value(nullValue()));
    }

    // --- 9. 401 ---

    @Test
    void sinTokenEs401() throws Exception {
        mockMvc.perform(get("/api/conocimiento/hoy")).andExpect(status().isUnauthorized());
    }

    // --- ayudas ---

    /** Las filas de usuario_reto y usuario_pildora del usuario, con lo que podría cambiar una escritura. */
    private String estadoDeLasFilas() {
        List<?> retos = em.createQuery(
                        "SELECT ur.id, ur.venceEn FROM UsuarioReto ur WHERE ur.usuario.usuarioId = :u ORDER BY ur.id")
                .setParameter("u", usuario.getUsuarioId()).getResultList()
                .stream().map(f -> java.util.Arrays.toString((Object[]) f)).toList();
        List<?> pildoras = em.createQuery(
                        "SELECT up.id, up.estado, up.fechaUltimaInteraccion FROM UsuarioPildora up " +
                        "WHERE up.usuario.usuarioId = :u ORDER BY up.id")
                .setParameter("u", usuario.getUsuarioId()).getResultList()
                .stream().map(f -> java.util.Arrays.toString((Object[]) f)).toList();
        return retos + "|" + pildoras;
    }

    private ResultActions pedir() throws Exception {
        return mockMvc.perform(get("/api/conocimiento/hoy").header("Authorization", token(usuario)));
    }

    private void vencidos(int cuantos, LocalDateTime venceEn) {
        Pildora p = pildora(null, 1);
        Usuario u = em.find(Usuario.class, usuario.getUsuarioId());
        for (int i = 0; i < cuantos; i++) {
            Reto reto = new Reto(p.getCodigo() + "-v" + i, p, "¿Cuál es la respuesta de prueba?",
                    List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
            reto.setInmediato(false);
            em.persist(reto);
            em.persist(new UsuarioReto(u, reto, venceEn.plusMinutes(i)));
        }
    }

    private void vencidoDe(Pildora p, Usuario quien, LocalDateTime venceEn) {
        Reto reto = reto(em.find(Pildora.class, p.getPildoraId()), false);
        em.persist(new UsuarioReto(em.find(Usuario.class, quien.getUsuarioId()), reto, venceEn));
    }

    /**
     * Lo que hace falta para que el freno actúe: cuatro píldoras aparte, sin
     * retos, leídas por primera vez hace 3 días, hace 2, ayer y hoy.
     */
    private void usoDeSobra() {
        for (int hace = 3; hace >= 0; hace--) {
            leerEn(pildora(null, 1), HOY.minusDays(hace), HOY.minusDays(hace).atTime(12, 0));
        }
    }

    private void quiereLaRama() {
        em.persist(new UsuarioCategoriaPreferencia(em.find(Usuario.class, usuario.getUsuarioId()),
                em.find(Categoria.class, rama.getCategoriaId()), EstadoPreferenciaCategoria.QUIERE,
                LocalDateTime.of(2026, 11, 1, 8, 0)));
    }

    private void principal(Pildora p) {
        em.persist(new PildoraCategoria(em.find(Pildora.class, p.getPildoraId()),
                em.find(Categoria.class, rama.getCategoriaId()), true));
    }

    private void encolar(Pildora p, LocalDateTime desde) {
        em.persist(new UsuarioPildora(em.find(Usuario.class, usuario.getUsuarioId()),
                em.find(Pildora.class, p.getPildoraId()), EstadoPildora.EN_COLA, 0, desde));
    }

    private void usuarioConZona(String zona) {
        em.find(Usuario.class, usuario.getUsuarioId()).setZonaHoraria(zona);
    }

    private void leerEn(Pildora p, LocalDate dia, LocalDateTime leidaEn) {
        leerComoEn(usuario, p, dia, leidaEn);
    }

    private void leerComoEn(Usuario quien, Pildora p, LocalDate dia, LocalDateTime leidaEn) {
        em.persist(new LecturaPildora(em.find(Usuario.class, quien.getUsuarioId()),
                em.find(Pildora.class, p.getPildoraId()), UUID.randomUUID(), dia, leidaEn));
    }

    private void contestarEn(Reto reto, LocalDate dia, LocalDateTime respondidaEn) {
        contestarComoEn(usuario, reto, dia, respondidaEn);
    }

    private void contestarComoEn(Usuario quien, Reto reto, LocalDate dia, LocalDateTime respondidaEn) {
        em.persist(new RespuestaReto(em.find(Usuario.class, quien.getUsuarioId()),
                em.find(Reto.class, reto.getRetoId()), UUID.randomUUID(), 1, true, dia, respondidaEn));
    }

    /** Leída y con el inmediato contestado, ese día. */
    private void hacerEn(Pildora p, LocalDate dia) {
        hacerComoEn(usuario, p, dia);
    }

    private void hacerComoEn(Usuario quien, Pildora p, LocalDate dia) {
        minuto++;
        LocalDateTime hora = dia.atTime(9, 0).plusMinutes(minuto);
        leerComoEn(quien, p, dia, hora);
        List<Integer> inmediatos = em.createQuery(
                        "SELECT r.retoId FROM Reto r WHERE r.pildora.pildoraId = :p AND r.inmediato = true", Integer.class)
                .setParameter("p", p.getPildoraId()).getResultList();
        for (Integer retoId : inmediatos) {
            em.persist(new RespuestaReto(em.find(Usuario.class, quien.getUsuarioId()),
                    em.find(Reto.class, retoId), UUID.randomUUID(), 1, true, dia, hora.plusSeconds(30)));
        }
    }

    private String token(Usuario quien) {
        return "Bearer " + jwtUtil.generateToken(quien.getUsuarioId(), quien.getEmail());
    }

    private Usuario nuevoUsuario(String marca) {
        Usuario u = new Usuario();
        u.setNombre("Test Hoy");
        u.setUsername("test-hoy-" + marca + "-" + System.nanoTime());
        u.setEmail("test-hoy-" + marca + "-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private Temario temario(String marca, int orden) {
        Temario t = new Temario("temario-hoy-" + marca + "-" + System.nanoTime(), rama, "Ruta de prueba", null,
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
        p.setCodigo("pildora-hoy-" + System.nanoTime() + "-" + contador);
        p.setTemario(deRuta);
        p.setNivel(nivel);
        p.setOrdenTemario(contador);
        em.persist(p);
        return p;
    }

    private Reto reto(Pildora p, boolean inmediato) {
        Reto reto = new Reto(p.getCodigo() + "-r", p, "¿Cuál es la respuesta de prueba?",
                List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
        reto.setInmediato(inmediato);
        em.persist(reto);
        return reto;
    }
}
