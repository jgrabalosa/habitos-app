package com.norday.conocimiento.service;

import com.norday.conocimiento.model.NivelRuta;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.core.model.Usuario;
import com.norday.gamificacion.service.LogroService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.norday.conocimiento.config.LogrosConocimientoInitializer.*;

/**
 * Los logros de Norday Conocimiento. Son logros de estado: se miran todos cada
 * vez que se lee o se contesta, no solo al cruzar el umbral, así que una
 * lectura que llega tarde también los da. No se retiran nunca.
 *
 * Quien llama tiene la transacción abierta y el usuario bloqueado: dos
 * peticiones a la vez no pueden dar el mismo logro dos veces.
 */
@Service
public class LogrosConocimientoService {

    @Autowired private LogroService logroService;
    @Autowired private RachaService rachaService;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private IPildoraDAO pildoraDAO;

    public void evaluar(Usuario usuario) {
        int usuarioId = usuario.getUsuarioId();
        PildorasHechasService.Progreso progreso = hechasService.progreso(usuarioId);
        if (!progreso.leidas().isEmpty()) {
            logroService.otorgarSiNoTiene(usuario, PRIMERA_PILDORA);
        }

        long aciertos = respuestaDAO.contarAciertos(usuarioId);
        if (aciertos >= 1) logroService.otorgarSiNoTiene(usuario, PRIMER_ACIERTO);
        if (aciertos >= 50) logroService.otorgarSiNoTiene(usuario, ACIERTOS_50);

        int mejor = rachaService.de(usuario).mejor();
        if (mejor >= 3) logroService.otorgarSiNoTiene(usuario, RACHA_3);
        if (mejor >= 7) logroService.otorgarSiNoTiene(usuario, RACHA_7);
        if (mejor >= 30) logroService.otorgarSiNoTiene(usuario, RACHA_30);

        Set<Integer> hechas = progreso.hechas();
        if (hechas.size() >= 10) logroService.otorgarSiNoTiene(usuario, PILDORAS_10);
        if (ramasDe(hechas) >= 3) logroService.otorgarSiNoTiene(usuario, TRES_RAMAS);
        if (!hechas.isEmpty() && hayNivelCompleto(hechas)) {
            logroService.otorgarSiNoTiene(usuario, NIVEL_COMPLETO);
        }
    }

    /** Cuántas ramas principales distintas hay entre las píldoras hechas. */
    private int ramasDe(Set<Integer> hechas) {
        if (hechas.isEmpty()) return 0;
        Set<Integer> ramas = new HashSet<>();
        for (PildoraCategoria principal : pildoraDAO.findPrincipales(hechas)) {
            ramas.add(principal.getCategoria().getCategoriaId());
        }
        return ramas.size();
    }

    /** Alguna ruta con un nivel con píldoras donde todas están hechas. */
    private boolean hayNivelCompleto(Set<Integer> hechas) {
        Map<Integer, List<Pildora>> porRuta = new LinkedHashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            porRuta.computeIfAbsent(pildora.getTemario().getTemarioId(), t -> new ArrayList<>()).add(pildora);
        }
        for (List<Pildora> ruta : porRuta.values()) {
            for (NivelRuta nivel : CandadoNiveles.calcular(ruta, hechas)) {
                if (nivel.total() > 0 && nivel.hechas() == nivel.total()) return true;
            }
        }
        return false;
    }
}
