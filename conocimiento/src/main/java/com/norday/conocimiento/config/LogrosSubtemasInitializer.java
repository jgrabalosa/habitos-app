package com.norday.conocimiento.config;

import com.norday.conocimiento.repository.IUsuarioTemarioDAO;
import com.norday.conocimiento.service.LogrosSubtemas;
import com.norday.conocimiento.service.SubtemasService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Al arrancar, los logros de las medallas de cada subtema (LogrosSubtemas): el
 * catálogo como el contenido y, a quien ya tuviera medallas de antes de que
 * fueran logros, los suyos. Sin celebrarlos: no hay nadie delante.
 */
@Component
public class LogrosSubtemasInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LogrosSubtemasInitializer.class);

    @Autowired private LogrosSubtemas logros;
    @Autowired private SubtemasService subtemasService;
    @Autowired private IUsuarioTemarioDAO usuarioTemarioDAO;

    @Override
    public void run(String... args) {
        logros.ponerCatalogoAlDia();
        for (int usuarioId : usuarioTemarioDAO.findUsuariosConMedallasSinLogro()) {
            // Cada uno en su transacción y con su bloqueo: un fallo no para a los demás.
            try {
                subtemasService.ponerAlDiaDe(usuarioId);
            } catch (RuntimeException e) {
                log.warn("No se han podido dar los logros de sus medallas al usuario {}", usuarioId, e);
            }
        }
    }
}
