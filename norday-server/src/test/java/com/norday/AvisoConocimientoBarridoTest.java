package com.norday;

import com.norday.conocimiento.model.AvisoConocimiento;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.repository.IAvisoConocimientoDAO;
import com.norday.conocimiento.service.AvisoConocimientoScheduler;
import com.norday.conocimiento.service.AvisoConocimientoService;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.service.DispositivoService;
import com.norday.core.service.NotificacionService;
import com.norday.core.service.UsuarioService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El barrido del aviso diario de Conocimiento contra Postgres de verdad, como
 * AvisosAppBarridoTest: sin @Transactional (el barrido no lo es), datos
 * confirmados y borrados al final, y solo el envío a Firebase es falso.
 *
 * "Hoy" es el viernes 20-nov-2026; las 20:00 de Madrid (CET, UTC+1) son las 19:00Z.
 */
@SpringBootTest
class AvisoConocimientoBarridoTest {

    static final Instant MADRID_20_00 = Instant.parse("2026-11-20T19:00:00Z");
    static final LocalDate HOY = LocalDate.of(2026, 11, 20);

    @Autowired AvisoConocimientoScheduler scheduler;
    @Autowired AvisoConocimientoService avisoService;
    @Autowired DispositivoService dispositivoService;
    @Autowired UsuarioService usuarioService;
    @Autowired IAvisoConocimientoDAO avisoDAO;
    @Autowired com.norday.conocimiento.repository.IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired com.norday.conocimiento.repository.ILecturaPildoraDAO lecturaDAO;
    @Autowired PlatformTransactionManager transacciones;
    @PersistenceContext EntityManager em;

    // Los mismos espías que los demás tests de Conocimiento: comparten contexto.
    @MockitoSpyBean RelojConocimiento reloj;
    @MockitoSpyBean InterruptorRetos retos;

    NotificacionService envio;
    NotificacionService envioReal;
    final List<Integer> creados = new ArrayList<>();
    final List<Integer> pildoras = new ArrayList<>();
    int contador;
    Integer temaId;

    @BeforeEach
    void envioFalso() {
        doReturn(true).when(retos).activos();
        envioReal = (NotificacionService) ReflectionTestUtils.getField(scheduler, "notificacionService");
        envio = mock(NotificacionService.class);
        ReflectionTestUtils.setField(scheduler, "notificacionService", envio);
    }

    @AfterEach
    void envioRealYBorrado() {
        ReflectionTestUtils.setField(scheduler, "notificacionService", envioReal);
        for (int id : creados) {
            usuarioService.eliminarCuenta(id);
        }
        // El contenido de prueba, después de las cuentas.
        if (!pildoras.isEmpty()) {
            enTransaccion(() -> {
                em.createQuery("DELETE FROM Reto r WHERE r.pildora.pildoraId IN :ids")
                        .setParameter("ids", pildoras).executeUpdate();
                em.createQuery("DELETE FROM Pildora p WHERE p.pildoraId IN :ids")
                        .setParameter("ids", pildoras).executeUpdate();
                if (temaId != null) {
                    em.createQuery("DELETE FROM Temario t WHERE t.categoria.categoriaId = :id")
                            .setParameter("id", temaId).executeUpdate();
                    em.createQuery("DELETE FROM CategoriaConocimiento c WHERE c.categoriaId = :id")
                            .setParameter("id", temaId).executeUpdate();
                }
                return null;
            });
        }
    }

    <T> T enTransaccion(Supplier<T> accion) {
        return new TransactionTemplate(transacciones).execute(status -> accion.get());
    }

    /** Un usuario con token de Conocimiento y de Habits, y su id. */
    int usuario(String zona) {
        int id = enTransaccion(() -> {
            Usuario u = new Usuario();
            u.setNombre("Test aviso conocimiento");
            u.setUsername("test-avc-" + System.nanoTime());
            u.setEmail("test-avc-" + System.nanoTime() + "@example.com");
            u.setContrasena("contrasenaDePrueba");
            u.setProveedorAuth("LOCAL");
            u.setFechaRegistro(LocalDateTime.now());
            u.setIdioma("es");
            u.setZonaHoraria(zona);
            em.persist(u);
            em.flush();
            return u.getUsuarioId();
        });
        creados.add(id);
        dispositivoService.registrarToken(id, AppNorday.CONOCIMIENTO, "con-" + id);
        dispositivoService.registrarToken(id, AppNorday.HABITOS, "hab-" + id);
        return id;
    }

    int usuario() {
        return usuario("Europe/Madrid");
    }

    int pildora() {
        contador++;
        int id = enTransaccion(() -> {
            Pildora p = new Pildora("Píldora de aviso " + contador, "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-avc-" + System.nanoTime() + "-" + contador);
            p.setNivel(1);
            p.setOrdenTemario(contador);
            em.persist(p);
            em.flush();
            return p.getPildoraId();
        });
        pildoras.add(id);
        return id;
    }

    /** Un reto (inmediato o no) de una píldora nueva, y devuelve su id. */
    int reto(int pildoraId, boolean inmediato) {
        contador++;
        return enTransaccion(() -> {
            Pildora p = em.find(Pildora.class, pildoraId);
            Reto reto = new Reto(p.getCodigo() + "-r" + contador, p, "¿Cuál es la respuesta de prueba?",
                    List.of("Una", "Otra", "La tercera"), 1, "Porque sí.");
            reto.setInmediato(inmediato);
            em.persist(reto);
            em.flush();
            return reto.getRetoId();
        });
    }

    /** Un reto en la bandeja desde el 1 de noviembre. */
    void retoVencido(int usuarioId, int retoId) {
        enTransaccion(() -> {
            em.persist(new UsuarioReto(em.find(Usuario.class, usuarioId), em.find(Reto.class, retoId),
                    LocalDateTime.of(2026, 11, 1, 8, 0).plusMinutes(contador++)));
            return null;
        });
    }

    void retosVencidos(int usuarioId, int cuantos) {
        int p = pildora();
        for (int i = 0; i < cuantos; i++) {
            retoVencido(usuarioId, reto(p, false));
        }
    }

    void lectura(int usuarioId, LocalDate dia) {
        int p = pildora();
        enTransaccion(() -> {
            em.persist(new LecturaPildora(em.find(Usuario.class, usuarioId), em.find(Pildora.class, p),
                    UUID.randomUUID(), dia, dia.atTime(9, 0)));
            return null;
        });
    }

    /** Una píldora «por leer» con ese título, desde ese día de noviembre. */
    void porLeer(int usuarioId, String titulo, int dia) {
        int p = pildora();
        enTransaccion(() -> {
            em.find(Pildora.class, p).setTitulo(titulo);
            em.persist(new UsuarioPildora(em.find(Usuario.class, usuarioId), em.find(Pildora.class, p),
                    EstadoPildora.EN_COLA, 0, LocalDateTime.of(2026, 11, dia, 8, 0)));
            return null;
        });
    }

    /** Un subtema publicado con una píldora que nadie tiene. */
    void subtema(String titulo) {
        int p = pildora();
        enTransaccion(() -> {
            Categoria tema = new Categoria("TEMA_AVC_" + System.nanoTime(), "Tema de prueba", null, null, null, 1);
            em.persist(tema);
            temaId = tema.getCategoriaId();
            Temario subtema = new Temario("temario-avc-" + System.nanoTime(), tema, titulo, null, 1);
            em.persist(subtema);
            em.find(Pildora.class, p).setTemario(subtema);
            return null;
        });
    }

    void respuesta(int usuarioId, LocalDate dia, int retoId) {
        enTransaccion(() -> {
            em.persist(new RespuestaReto(em.find(Usuario.class, usuarioId), em.find(Reto.class, retoId),
                    UUID.randomUUID(), 1, true, dia, dia.atTime(9, 0)));
            return null;
        });
    }

    void aviso(int usuarioId, boolean activo, LocalTime hora) {
        enTransaccion(() -> {
            AvisoConocimiento aviso = new AvisoConocimiento(em.find(Usuario.class, usuarioId));
            aviso.setActivo(activo);
            aviso.setHora(hora);
            avisoDAO.save(aviso);
            return null;
        });
    }

    void noSale(int id, Instant cuando) {
        scheduler.enviarAvisos(cuando);
        verify(envio, never()).enviarNotificacion(eq("con-" + id), anyString(), anyString());
        verify(envio, never()).enviarNotificacion(eq("hab-" + id), anyString(), anyString());
    }

    void sale(int id, Instant cuando) {
        scheduler.enviarAvisos(cuando);
        verify(envio, times(1)).enviarNotificacion(eq("con-" + id), anyString(), anyString());
    }

    String[] textos(int id) {
        ArgumentCaptor<String> titulo = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> cuerpo = ArgumentCaptor.forClass(String.class);
        verify(envio).enviarNotificacion(eq("con-" + id), titulo.capture(), cuerpo.capture());
        return new String[]{titulo.getValue(), cuerpo.getValue()};
    }

    // --- Los tests ---

    @Test
    void aLasVeinteDeMadridSinFila_unAvisoConElTextoDeUno_yNoSeRepiteElMismoDia() {
        int id = usuario();
        retosVencidos(id, 1);

        sale(id, MADRID_20_00);
        String[] t = textos(id);
        assertEquals("¿Todavía te acuerdas?", t[0]);
        assertEquals("Nori te guarda un reto. Es medio minuto.", t[1]);
        assertEquals(HOY, avisoDAO.findByUsuario(id).getUltimoAviso());

        clearInvocations(envio);
        noSale(id, MADRID_20_00.plusSeconds(300)); // 20:05

        // Al día siguiente, otra vez.
        sale(id, MADRID_20_00.plusSeconds(86400));
        assertEquals(HOY.plusDays(1), avisoDAO.findByUsuario(id).getUltimoAviso());
    }

    @Test
    void laVentana_noAntesDeLaHora_siHastaLaHoraMasUnaMenosUnMinuto() {
        int id = usuario();
        retosVencidos(id, 1);

        noSale(id, MADRID_20_00.minusSeconds(300));        // 19:55
        sale(id, MADRID_20_00.plusSeconds(55 * 60));        // 20:55: barridos perdidos
    }

    @Test
    void aLasVeintiunoNoSale() {
        int id = usuario();
        retosVencidos(id, 1);

        noSale(id, MADRID_20_00.plusSeconds(3600));         // 21:00
    }

    @Test
    void laVentanaNoPasaDeMedianoche() {
        int id = usuario();
        retosVencidos(id, 1);
        aviso(id, true, LocalTime.of(23, 30));

        // 23:59 de Madrid del 20: dentro. 00:00 del 21: ya es otro día y no es su hora.
        sale(id, Instant.parse("2026-11-20T22:59:00Z"));
        clearInvocations(envio);
        noSale(id, Instant.parse("2026-11-20T23:00:00Z"));
    }

    @Test
    void laHoraElegidaVaEnLaZonaDelUsuario() {
        // 11:00Z son las 08:00 en Sao Paulo (UTC-3) y las 12:00 en Madrid.
        Instant ochoEnSaoPaulo = Instant.parse("2026-11-20T11:00:00Z");
        int id = usuario("America/Sao_Paulo");
        retosVencidos(id, 1);
        aviso(id, true, LocalTime.of(8, 0));

        noSale(id, MADRID_20_00); // 19:00Z = 16:00 en Sao Paulo
        sale(id, ochoEnSaoPaulo);
    }

    @Test
    void noSale_conElAvisoApagado() {
        int id = usuario();
        retosVencidos(id, 1);
        aviso(id, false, LocalTime.of(20, 0));

        noSale(id, MADRID_20_00);
    }

    /** T-343: «Avisos de Norday» es de Habits; el aviso de Conocimiento solo mira el suyo. */
    @Test
    void sale_conLosAvisosDeNordayDeHabitsApagados_ysiElDeConocimientoEstaEncendido() {
        int id = usuario();
        retosVencidos(id, 1);
        aviso(id, true, LocalTime.of(20, 0));
        apagarAvisosDeHabits(id);

        sale(id, MADRID_20_00);
    }

    @Test
    void noSale_conElDeConocimientoApagado_aunqueLosDeHabitsEstenEncendidos() {
        int id = usuario();
        retosVencidos(id, 1);
        aviso(id, false, LocalTime.of(20, 0));

        noSale(id, MADRID_20_00);
    }

    @Test
    void laCribaDeRetosEnBandeja_incluyeAQuienTieneApagadosLosAvisosDeHabits() {
        int id = usuario();
        retosVencidos(id, 1);
        apagarAvisosDeHabits(id);

        List<Integer> ids = usuarioRetoDAO.findUsuariosConRetosEnBandeja(
                LocalDateTime.of(2026, 11, 20, 19, 0)).stream().map(Usuario::getUsuarioId).toList();
        assertTrue(ids.contains(id), ids.toString());
    }

    @Test
    void laCribaDeActividad_incluyeAQuienTieneApagadosLosAvisosDeHabits() {
        int id = usuario();
        lectura(id, HOY.minusDays(1));
        apagarAvisosDeHabits(id);

        List<Integer> ids = lecturaDAO.findUsuariosConActividadDesde(HOY.minusDays(4)).stream()
                .map(Usuario::getUsuarioId).toList();
        assertTrue(ids.contains(id), ids.toString());
    }

    void apagarAvisosDeHabits(int id) {
        enTransaccion(() -> {
            em.find(Usuario.class, id).setAvisosApp(false);
            return null;
        });
    }

    @Test
    void noSale_siHoyHaLeido() {
        int id = usuario();
        retosVencidos(id, 2);
        lectura(id, HOY);

        noSale(id, MADRID_20_00);
    }

    @Test
    void noSale_siHoyHaContestado() {
        int id = usuario();
        retosVencidos(id, 2);
        int r = reto(pildora(), false);
        respuesta(id, HOY, r);

        noSale(id, MADRID_20_00);
    }

    @Test
    void noSale_sinRetosVencidosNiActividad() {
        int id = usuario();
        int r = reto(pildora(), false);
        enTransaccion(() -> {
            em.persist(new UsuarioReto(em.find(Usuario.class, id), em.find(Reto.class, r),
                    LocalDateTime.of(2026, 12, 1, 8, 0))); // todavía no vence
            return null;
        });

        noSale(id, MADRID_20_00);
    }

    @Test
    void noSale_conSoloUnInmediato_contestadoOSinContestar() {
        int sinContestar = usuario();
        retoVencido(sinContestar, reto(pildora(), true));
        int contestado = usuario();
        int inmediato = reto(pildora(), true);
        retoVencido(contestado, inmediato);
        respuesta(contestado, HOY.minusDays(3), inmediato); // sin racha viva

        noSale(sinContestar, MADRID_20_00);
        noSale(contestado, MADRID_20_00);
    }

    @Test
    void noSale_conElTokenSoloDeHabits() {
        int id = usuario();
        retosVencidos(id, 1);
        dispositivoService.olvidarToken(id, AppNorday.CONOCIMIENTO, "con-" + id);

        noSale(id, MADRID_20_00);
    }

    @Test
    void conTresRetos_elTextoDiceTres_yConOnce_dice8() {
        int tres = usuario();
        retosVencidos(tres, 3);
        int once = usuario();
        retosVencidos(once, 11);

        scheduler.enviarAvisos(MADRID_20_00);

        assertEquals("Nori te guarda 3 retos. Unos minutos y listo.", textos(tres)[1]);
        assertEquals("Nori te guarda 8 retos. Unos minutos y listo.", textos(once)[1]);
    }

    // --- Lo «por leer» y los subtemas (T-372) ---

    @Test
    void conAlgoPorLeer_diceElTituloDeLaUltimaQueDejo() {
        doReturn(false).when(retos).activos();
        int id = usuario();
        lectura(id, HOY.minusDays(1));
        porLeer(id, "La primera", 1);
        porLeer(id, "La última", 2);
        retosVencidos(id, 1); // apagados, no cuentan

        sale(id, MADRID_20_00);
        assertEquals("Tienes «La última» esperándote", textos(id)[0]);
        assertEquals("La dejaste por leer. Son un par de minutos.", textos(id)[1]);
        assertEquals(HOY, avisoDAO.findByUsuario(id).getUltimoAviso());
        clearInvocations(envio);
        noSale(id, MADRID_20_00.plusSeconds(300));
    }

    @Test
    void sinNadaPorLeer_preguntaPorUnSubtemaDelQueLeQuedan() {
        doReturn(false).when(retos).activos();
        int id = usuario();
        lectura(id, HOY.minusDays(3));
        subtema("Subtema de prueba");

        sale(id, MADRID_20_00);
        assertEquals("¿Una de Subtema de prueba?", textos(id)[0]);
        assertEquals("Te enseño unas cuantas y tú eliges.", textos(id)[1]);
    }

    @Test
    void sinNadaPorLeerNiPorConseguir_noSale() {
        doReturn(false).when(retos).activos();
        int id = usuario();
        lectura(id, HOY.minusDays(1));

        noSale(id, MADRID_20_00);
    }

    @Test
    void aLosCatorceDiasSale_yALosQuinceYaNo_niAQuienNuncaHaLeido() {
        doReturn(false).when(retos).activos();
        subtema("Subtema de prueba");
        int catorce = usuario();
        lectura(catorce, HOY.minusDays(14));
        int quince = usuario();
        lectura(quince, HOY.minusDays(15));
        int nunca = usuario();
        porLeer(nunca, "Una", 1);

        sale(catorce, MADRID_20_00);
        clearInvocations(envio);
        noSale(quince, MADRID_20_00);
        noSale(nunca, MADRID_20_00);
    }

    @Test
    void conRetosEncendidos_vanAntesQueLoPorLeer() {
        int id = usuario();
        lectura(id, HOY.minusDays(1));
        porLeer(id, "Una", 1);
        retosVencidos(id, 1);

        sale(id, MADRID_20_00);
        assertEquals("Nori te guarda un reto. Es medio minuto.", textos(id)[1]);
    }

    @Test
    void conElTokenDadoDeBaja_seOlvidaElDeConocimiento_yQuedaElDeHabits() {
        int id = usuario();
        retosVencidos(id, 1);
        when(envio.enviarNotificacion(eq("con-" + id), anyString(), anyString())).thenReturn(true);

        scheduler.enviarAvisos(MADRID_20_00);

        assertNull(dispositivoService.tokensDe(List.of(id), AppNorday.CONOCIMIENTO).get(id));
        assertEquals("hab-" + id, dispositivoService.tokensDe(List.of(id), AppNorday.HABITOS).get(id));
    }

    @Test
    void unEnvioQueFalla_noDejaSinAvisoAlSiguiente() {
        int malo = usuario();
        retosVencidos(malo, 1);
        int bueno = usuario();
        retosVencidos(bueno, 1);
        when(envio.enviarNotificacion(eq("con-" + malo), anyString(), anyString()))
                .thenThrow(new IllegalStateException("fallo de prueba"));

        scheduler.enviarAvisos(MADRID_20_00);

        verify(envio, times(1)).enviarNotificacion(eq("con-" + bueno), anyString(), anyString());
    }

    @Test
    void apuntarDosVecesElMismoDia_trueYLuegoFalse_ySiHayCuentaQueYaNoExiste_false() {
        int id = usuario();

        assertTrue(avisoService.apuntar(id, HOY));
        assertFalse(avisoService.apuntar(id, HOY));
        assertTrue(avisoService.apuntar(id, HOY.plusDays(1)));

        int borrada = usuario();
        creados.remove((Integer) borrada);
        usuarioService.eliminarCuenta(borrada);
        assertFalse(avisoService.apuntar(borrada, HOY));
    }

    @Test
    void apuntar_conElAvisoApagadoEntretanto_false() {
        int id = usuario();
        aviso(id, false, LocalTime.of(20, 0));

        assertFalse(avisoService.apuntar(id, HOY));
    }
}
