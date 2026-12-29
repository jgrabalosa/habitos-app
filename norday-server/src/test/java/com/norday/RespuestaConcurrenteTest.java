package com.norday;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.model.dto.PeticionRespuestaDTO;
import com.norday.conocimiento.service.ConflictoConocimientoException;
import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.conocimiento.service.RelojConocimiento;
import com.norday.conocimiento.service.RespuestaService;
import com.norday.core.model.Usuario;
import com.norday.core.service.UsuarioService;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.UsuarioMonedaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

/**
 * Dos respuestas a la vez al reto inmediato, el que pagaría dos veces. Con la
 * misma clave: una fila, un repaso y un solo pago. Con claves distintas: una
 * entra y la otra es RETO_NO_PENDIENTE. El usuario bloqueado las ordena.
 *
 * Sin @Transactional: cada hilo necesita ver lo que el otro confirma.
 */
@SpringBootTest
class RespuestaConcurrenteTest {

    @Autowired private RespuestaService respuestaService;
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
    private Integer retoId;
    private Usuario usuario;

    @BeforeEach
    void preparar() {
        doReturn(true).when(retos).activos();
        String sufijo = String.valueOf(System.nanoTime());
        tx.executeWithoutResult(e -> {
            Usuario u = new Usuario();
            u.setNombre("Test Respuesta Concurrente");
            u.setUsername("test-resc-" + sufijo);
            u.setEmail("test-resc-" + sufijo + "@example.com");
            u.setContrasena("contrasenaDePrueba");
            u.setProveedorAuth("LOCAL");
            u.setFechaRegistro(LocalDateTime.now());
            u.setIdioma("es");
            u.setZonaHoraria("Europe/Madrid");
            em.persist(u);
            usuarioId = u.getUsuarioId();

            Categoria rama = new Categoria("RAMA_RESC_" + sufijo, "Rama de prueba", null, null, null, 1);
            em.persist(rama);
            categoriaId = rama.getCategoriaId();
            Temario ruta = new Temario("temario-resc-" + sufijo, rama, "Ruta de prueba", null, 1);
            em.persist(ruta);
            temarioId = ruta.getTemarioId();
            Pildora p = new Pildora("Píldora de prueba", "Gancho de prueba", "Texto de prueba",
                    null, null, true, LocalDateTime.of(2026, 11, 1, 8, 0));
            p.setCodigo("pildora-resc-" + sufijo);
            p.setTemario(ruta);
            p.setNivel(1);
            p.setOrdenTemario(1);
            em.persist(p);
            pildoraId = p.getPildoraId();
            Reto reto = new Reto(p.getCodigo() + "-inm", p, "¿Cuál es la respuesta de prueba?",
                    java.util.List.of("Una", "Otra"), 0, "Porque sí.");
            reto.setInmediato(true);
            em.persist(reto);
            em.flush();
            retoId = reto.getRetoId();
            // Vence desde hace una hora: ya se puede contestar.
            em.persist(new UsuarioReto(u, reto, LocalDateTime.now(java.time.ZoneOffset.UTC).minusHours(1)));
        });
        mascotaService.obtenerOCrear(usuarioId);
        usuario = tx.execute(e -> em.find(Usuario.class, usuarioId));
    }

    @AfterEach
    void borrar() {
        if (hilos != null) hilos.shutdownNow();
        if (usuarioId != null && tx.execute(e -> em.find(Usuario.class, usuarioId)) != null) {
            usuarioService.eliminarCuenta(usuarioId);
        }
        // Primero lo que cuelga: reto, píldora, ruta, rama.
        tx.executeWithoutResult(e -> {
            if (retoId != null) {
                Reto reto = em.find(Reto.class, retoId);
                if (reto != null) em.remove(reto);
            }
            em.flush();
            if (pildoraId != null) {
                Pildora p = em.find(Pildora.class, pildoraId);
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
    void dosRespuestasConLaMismaClaveGuardanUnaFilaYPaganUnaVez() throws Exception {
        PeticionRespuestaDTO peticion = new PeticionRespuestaDTO(UUID.randomUUID().toString(), 0);

        Future<RespuestaService.Resultado> uno = lanzar(peticion);
        Future<RespuestaService.Resultado> otro = lanzar(peticion);
        RespuestaService.Resultado a = uno.get(60, TimeUnit.SECONDS);
        RespuestaService.Resultado b = otro.get(60, TimeUnit.SECONDS);

        assertNotEquals(a.nueva(), b.nueva(), "uno guarda y el otro encuentra la fila");
        assertEquals(a.respuesta(), b.respuesta());
        assertEquals(5, a.respuesta().premio().monedas());
        assertEquals(1, filas("respuesta_reto"));
        Integer repasos = tx.execute(e -> em.createQuery(
                "SELECT ur.repasos FROM UsuarioReto ur WHERE ur.usuario.usuarioId = :u", Integer.class)
                .setParameter("u", usuarioId).getSingleResult());
        assertEquals(1, repasos.intValue());
        // 5 de la respuesta, una sola vez. Su logro no está activo: el arranque es con los retos apagados.
        assertEquals(5, usuarioMonedaService.consultarSaldo(usuarioId));
    }

    @Test
    void dosRespuestasConClavesDistintasAlMismoRetoEntraUnaYLaOtraEsNoPendiente() throws Exception {
        Future<RespuestaService.Resultado> uno =
                lanzar(new PeticionRespuestaDTO(UUID.randomUUID().toString(), 0));
        Future<RespuestaService.Resultado> otro =
                lanzar(new PeticionRespuestaDTO(UUID.randomUUID().toString(), 0));

        int entradas = 0;
        int rechazos = 0;
        for (Future<RespuestaService.Resultado> f : java.util.List.of(uno, otro)) {
            try {
                assertTrue(f.get(60, TimeUnit.SECONDS).nueva());
                entradas++;
            } catch (ExecutionException e) {
                assertInstanceOf(ConflictoConocimientoException.class, e.getCause());
                rechazos++;
            }
        }

        assertEquals(1, entradas);
        assertEquals(1, rechazos);
        assertEquals(1, filas("respuesta_reto"));
        // 5 de la respuesta, una sola vez. Su logro no está activo: el arranque es con los retos apagados.
        assertEquals(5, usuarioMonedaService.consultarSaldo(usuarioId));
    }

    private Future<RespuestaService.Resultado> lanzar(PeticionRespuestaDTO peticion) {
        if (hilos == null) {
            hilos = Executors.newFixedThreadPool(2);
            salida = new CyclicBarrier(2);
        }
        Callable<RespuestaService.Resultado> envio = () -> {
            salida.await(30, TimeUnit.SECONDS);
            return respuestaService.responder(usuario, retoId, peticion);
        };
        return hilos.submit(envio);
    }

    private CyclicBarrier salida;

    private long filas(String tabla) {
        return tx.execute(e -> ((Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM " + tabla + " WHERE usuario_id = :u")
                .setParameter("u", usuarioId).getSingleResult()).longValue());
    }
}
