package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.dto.PeticionLecturaDTO;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.LecturaService;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.core.model.Usuario;
import com.norday.core.service.UsuarioService;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.UsuarioMonedaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

/**
 * Dos envíos a la vez de la misma lectura: el usuario bloqueado hace que vayan
 * de uno en uno, y el segundo encuentra la fila del primero. Una sola fila,
 * un solo pago y el mismo premio en los dos.
 *
 * Sin @Transactional: cada hilo necesita ver lo que el otro confirma.
 */
@SpringBootTest
class LecturaConcurrenteTest {

    @Autowired private LecturaService lecturaService;
    @Autowired private UsuarioService usuarioService;
    @Autowired private UsuarioMonedaService usuarioMonedaService;
    @Autowired private MascotaService mascotaService;
    @Autowired private TransactionTemplate tx;

    // Los mismos espías que los demás tests de Conocimiento: comparten contexto.
    @MockitoSpyBean private RelojConocimiento reloj;
    @MockitoSpyBean private InterruptorRetos retos;

    @PersistenceContext
    private EntityManager em;

    private ExecutorService hilos;
    private Integer usuarioId;
    private Integer categoriaId;
    private Integer temarioId;
    private Integer pildoraId;
    private Integer segundaPildoraId;
    private final List<Integer> retoIds = new java.util.ArrayList<>();

    @AfterEach
    void borrar() {
        if (hilos != null) hilos.shutdownNow();
        if (usuarioId != null && tx.execute(e -> em.find(Usuario.class, usuarioId)) != null) {
            usuarioService.eliminarCuenta(usuarioId);
        }
        // Primero lo que cuelga: retos, píldora, ruta, rama.
        tx.executeWithoutResult(e -> {
            retoIds.forEach(id -> {
                Reto reto = em.find(Reto.class, id);
                if (reto != null) em.remove(reto);
            });
            em.flush();
            for (Integer id : new Integer[]{pildoraId, segundaPildoraId}) {
                Pildora p = id == null ? null : em.find(Pildora.class, id);
                if (p != null) em.remove(p);
            }
            em.flush();
            if (temarioId != null) {
                Temario t = em.find(Temario.class, temarioId);
                if (t != null) em.remove(t);
            }
            em.flush();
            if (categoriaId != null) {
                Categoria c = em.find(Categoria.class, categoriaId);
                if (c != null) em.remove(c);
            }
        });
    }

    @Test
    void dosEnviosAlaVezDeLaMismaClaveGuardanUnaFilaYPaganUnaVez() throws Exception {
        doReturn(true).when(retos).activos();
        String sufijo = String.valueOf(System.nanoTime());
        tx.executeWithoutResult(e -> {
            Usuario u = new Usuario();
            u.setNombre("Test Lectura Concurrente");
            u.setUsername("test-lecc-" + sufijo);
            u.setEmail("test-lecc-" + sufijo + "@example.com");
            u.setContrasena("contrasenaDePrueba");
            u.setProveedorAuth("LOCAL");
            u.setFechaRegistro(LocalDateTime.now());
            u.setIdioma("es");
            u.setZonaHoraria("Europe/Madrid");
            em.persist(u);
            usuarioId = u.getUsuarioId();

            Categoria rama = new Categoria("RAMA_LECC_" + sufijo, "Rama de prueba", null, null, null, 1);
            em.persist(rama);
            categoriaId = rama.getCategoriaId();
            Temario ruta = new Temario("temario-lecc-" + sufijo, rama, "Ruta de prueba", null, 1);
            em.persist(ruta);
            temarioId = ruta.getTemarioId();
            Pildora p = new Pildora("Píldora de prueba", "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-lecc-" + sufijo);
            p.setTemario(ruta);
            p.setNivel(1);
            p.setOrdenTemario(1);
            em.persist(p);
            pildoraId = p.getPildoraId();
            for (String marca : List.of("inm", "a", "b")) {
                Reto reto = new Reto(p.getCodigo() + "-" + marca, p, "¿Cuál es la respuesta de prueba?",
                        List.of("Una", "Otra"), 0, "Porque sí.");
                reto.setInmediato(marca.equals("inm"));
                em.persist(reto);
                em.flush();
                retoIds.add(reto.getRetoId());
            }
        });
        mascotaService.obtenerOCrear(usuarioId);
        Usuario usuario = tx.execute(e -> em.find(Usuario.class, usuarioId));
        PeticionLecturaDTO peticion = new PeticionLecturaDTO(UUID.randomUUID().toString(), pildoraId,
                Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.SECONDS).toString());

        hilos = Executors.newFixedThreadPool(2);
        CyclicBarrier salida = new CyclicBarrier(2);
        Callable<LecturaService.Resultado> envio = () -> {
            salida.await(30, TimeUnit.SECONDS);
            return lecturaService.registrar(usuario, peticion);
        };
        Future<LecturaService.Resultado> uno = hilos.submit(envio);
        Future<LecturaService.Resultado> otro = hilos.submit(envio);
        LecturaService.Resultado a = uno.get(60, TimeUnit.SECONDS);
        LecturaService.Resultado b = otro.get(60, TimeUnit.SECONDS);

        assertNotEquals(a.nueva(), b.nueva(), "uno guarda y el otro encuentra la fila");
        assertEquals(a.respuesta().premio(), b.respuesta().premio());
        assertEquals(5, a.respuesta().premio().monedas());
        assertEquals(2, a.respuesta().retosProgramados());
        assertEquals(2, b.respuesta().retosProgramados());
        long filas = tx.execute(e -> ((Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM lectura_pildora WHERE usuario_id = :u")
                .setParameter("u", usuarioId).getSingleResult()).longValue());
        assertEquals(1, filas);
        // 5 de la lectura y 50 de CONO_PRIMERA_PILDORA (T-322), una sola vez.
        assertEquals(5 + 50, usuarioMonedaService.consultarSaldo(usuarioId));
    }

    /** Con dos píldoras en el subtema, cada lectura da una medalla: la de la mitad y la de tenerlo entero. */
    @Test
    void dosLecturasAlaVezNoDanLaMismaMedalla() throws Exception {
        String sufijo = String.valueOf(System.nanoTime());
        List<Integer> dos = tx.execute(e -> {
            Usuario u = new Usuario();
            u.setNombre("Test Medalla Concurrente");
            u.setUsername("test-medc-" + sufijo);
            u.setEmail("test-medc-" + sufijo + "@example.com");
            u.setContrasena("contrasenaDePrueba");
            u.setProveedorAuth("LOCAL");
            u.setFechaRegistro(LocalDateTime.now());
            u.setIdioma("es");
            u.setZonaHoraria("Europe/Madrid");
            em.persist(u);
            usuarioId = u.getUsuarioId();
            Categoria rama = new Categoria("RAMA_MEDC_" + sufijo, "Rama de prueba", null, null, null, 1);
            em.persist(rama);
            categoriaId = rama.getCategoriaId();
            Temario ruta = new Temario("temario-medc-" + sufijo, rama, "Ruta de prueba", null, 1);
            em.persist(ruta);
            temarioId = ruta.getTemarioId();
            List<Integer> ids = new ArrayList<>();
            for (int i = 1; i <= 2; i++) {
                Pildora p = new Pildora("Píldora de prueba", "Gancho de prueba", "Texto de prueba",
                        null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
                p.setCodigo("pildora-medc-" + sufijo + "-" + i);
                p.setTemario(ruta);
                p.setNivel(1);
                p.setOrdenTemario(i);
                em.persist(p);
                ids.add(p.getPildoraId());
            }
            return ids;
        });
        pildoraId = dos.get(0);
        segundaPildoraId = dos.get(1);
        mascotaService.obtenerOCrear(usuarioId);
        Usuario usuario = tx.execute(e -> em.find(Usuario.class, usuarioId));

        hilos = Executors.newFixedThreadPool(2);
        CyclicBarrier salida = new CyclicBarrier(2);
        List<Future<LecturaService.Resultado>> envios = new ArrayList<>();
        for (int id : dos) {
            PeticionLecturaDTO peticion = new PeticionLecturaDTO(UUID.randomUUID().toString(), id,
                    Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.SECONDS).toString());
            envios.add(hilos.submit(() -> {
                salida.await(30, TimeUnit.SECONDS);
                return lecturaService.registrar(usuario, peticion);
            }));
        }
        List<Integer> medallas = new ArrayList<>();
        for (Future<LecturaService.Resultado> envio : envios) {
            medallas.addAll(envio.get(60, TimeUnit.SECONDS).respuesta().medallas());
        }
        medallas.sort(null);
        assertEquals(List.of(2, 4), medallas);
        Integer guardadas = tx.execute(e -> em.createQuery(
                "SELECT ut.medallas FROM UsuarioTemario ut WHERE ut.usuario.usuarioId = :u", Integer.class)
                .setParameter("u", usuarioId).getSingleResult());
        assertEquals(4, guardadas.intValue());
    }
}
