package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.service.LimpiezaInvitadosScheduler;
import com.norday.core.service.UsuarioService;
import com.norday.habitos.model.Frecuencia;
import com.norday.habitos.model.Habito;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La limpieza de invitados abandonados (T-107c) contra Postgres de verdad.
 * Sin @Transactional: el borrado abre sus propias transacciones, así que los
 * datos se confirman y cada test borra lo que queda con la baja de la cuenta.
 */
@SpringBootTest
class LimpiezaInvitadosTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 1, 4, 40);

    @Autowired
    private LimpiezaInvitadosScheduler limpieza;
    @Autowired
    private UsuarioService usuarioService;
    @Autowired
    private PlatformTransactionManager transacciones;
    @PersistenceContext
    private EntityManager em;

    private final List<Integer> creados = new ArrayList<>();

    @AfterEach
    void borrar() {
        for (int id : creados) {
            if (existe(id)) {
                usuarioService.eliminarCuenta(id);
            }
        }
    }

    private <T> T enTransaccion(Supplier<T> accion) {
        return new TransactionTemplate(transacciones).execute(status -> accion.get());
    }

    private int usuario(String proveedor, LocalDateTime ultimoAcceso, LocalDateTime fechaRegistro) {
        int id = enTransaccion(() -> {
            Usuario u = new Usuario();
            u.setNombre("Test limpieza");
            u.setUsername("test-limpieza-" + System.nanoTime());
            u.setEmail("test-limpieza-" + System.nanoTime() + "@example.com");
            u.setContrasena("contrasenaDePrueba");
            u.setProveedorAuth(proveedor);
            u.setFechaRegistro(fechaRegistro);
            u.setUltimoAcceso(ultimoAcceso);
            u.setIdioma("es");
            u.setZonaHoraria("Europe/Madrid");
            em.persist(u);
            em.flush();
            return u.getUsuarioId();
        });
        creados.add(id);
        return id;
    }

    private boolean existe(int id) {
        return enTransaccion(() -> ((Number) em.createNativeQuery(
                "SELECT count(*) FROM usuario WHERE usuario_id = :id")
                .setParameter("id", id).getSingleResult()).intValue() == 1);
    }

    private int habitosDe(int usuarioId) {
        return enTransaccion(() -> ((Number) em.createNativeQuery(
                "SELECT count(*) FROM habito WHERE propietario_id = :id")
                .setParameter("id", usuarioId).getSingleResult()).intValue());
    }

    @Test
    void invitadoSinAbrirHace91Dias_seBorraConSusDatos() {
        int id = usuario("INVITADO", AHORA.minusDays(91), AHORA.minusDays(200));
        enTransaccion(() -> {
            Habito h = new Habito("Leer", null, Frecuencia.DIARIO, 1, em.find(Usuario.class, id), null,
                    LocalDate.of(2026, 1, 1));
            h.setRecordatorioActivo(false);
            em.persist(h);
            return null;
        });
        assertEquals(1, habitosDe(id));

        limpieza.limpiar(AHORA);

        assertFalse(existe(id));
        assertEquals(0, habitosDe(id));
    }

    @Test
    void invitadoAbiertoHace89Dias_seQueda() {
        int id = usuario("INVITADO", AHORA.minusDays(89), AHORA.minusDays(200));
        limpieza.limpiar(AHORA);
        assertTrue(existe(id));
    }

    @Test
    void sinUltimoAcceso_cuentaLaFechaDeRegistro() {
        int viejo = usuario("INVITADO", null, AHORA.minusDays(91));
        int reciente = usuario("INVITADO", null, AHORA.minusDays(10));
        limpieza.limpiar(AHORA);
        assertFalse(existe(viejo));
        assertTrue(existe(reciente));
    }

    @Test
    void lasCuentasRegistradas_noSeTocanNunca() {
        int local = usuario("LOCAL", AHORA.minusDays(400), AHORA.minusDays(500));
        int google = usuario("GOOGLE", null, AHORA.minusDays(400));
        limpieza.limpiar(AHORA);
        assertTrue(existe(local));
        assertTrue(existe(google));
    }

    @Test
    void conTopeDeDos_seBorranLosDosMasViejos() {
        // Muy viejos, para ir por delante de cualquier otro invitado de la base.
        int masViejo = usuario("INVITADO", AHORA.minusDays(3000), AHORA.minusDays(3100));
        int segundo = usuario("INVITADO", AHORA.minusDays(2999), AHORA.minusDays(3100));
        int tercero = usuario("INVITADO", AHORA.minusDays(2998), AHORA.minusDays(3100));

        limpieza.limpiar(AHORA, 2);

        assertFalse(existe(masViejo));
        assertFalse(existe(segundo));
        assertTrue(existe(tercero), "el tercero queda: el tope es 2");
    }
}
