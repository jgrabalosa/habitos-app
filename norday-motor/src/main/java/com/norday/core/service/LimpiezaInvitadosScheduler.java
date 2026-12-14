package com.norday.core.service;

import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Borra las cuentas de invitado que nadie ha abierto en {@link #DIAS_SIN_ABRIR}
 * días: sin el secreto, que solo estaba en un móvil, nadie puede volver a
 * entrar. Usa el mismo borrado que la baja de cuenta. Las cuentas registradas
 * no se tocan nunca. Ver docs/funcionamiento/cuenta-invitado.md, «Limpieza».
 */
@Component
public class LimpiezaInvitadosScheduler {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LimpiezaInvitadosScheduler.class);

    /** PROVISIONAL: el plazo lo decide Quim. */
    static final int DIAS_SIN_ABRIR = 90;

    static final int MAXIMO_POR_VUELTA = 500;

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private UsuarioService usuarioService;

    @Scheduled(cron = "0 40 4 * * *", zone = "UTC")
    public void ejecutar() {
        limpiar(LocalDateTime.now(ZoneOffset.UTC));
    }

    public void limpiar(LocalDateTime ahora) {
        limpiar(ahora, MAXIMO_POR_VUELTA);
    }

    /** El tope como parámetro solo para que lo use la prueba. */
    public void limpiar(LocalDateTime ahora, int maximo) {
        LocalDateTime limite = ahora.minusDays(DIAS_SIN_ABRIR);
        List<Integer> ids = usuarioDAO.idsInvitadosSinAbrirDesde(limite, maximo);
        int borrados = 0;
        int fallidos = 0;
        for (int id : ids) {
            try {
                // Se relee: si entretanto la cuenta pasó a normal, no se toca.
                Usuario usuario = usuarioDAO.findById(id);
                if (usuario == null || !"INVITADO".equals(usuario.getProveedorAuth())) {
                    continue;
                }
                usuarioService.eliminarCuenta(id);
                borrados++;
            } catch (RecursoNoEncontradoException e) {
                // Otro borrado se adelantó: no es un fallo.
            } catch (RuntimeException e) {
                fallidos++;
                log.warn("No se pudo borrar la cuenta de invitado {}", id, e);
            }
        }
        log.info("Limpieza de invitados: {} borrados, {} fallidos", borrados, fallidos);
    }
}
