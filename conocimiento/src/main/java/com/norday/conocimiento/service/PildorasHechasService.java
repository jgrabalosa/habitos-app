package com.norday.conocimiento.service;

import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRetoDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

/**
 * Qué píldoras ha hecho un usuario. Hecha = lectura terminada y reto inmediato
 * contestado, acertara o no; con los retos apagados (InterruptorRetos), con
 * leerla basta. Sale de las lecturas y las respuestas, nunca de
 * usuario_pildora.estado.
 */
@Service
public class PildorasHechasService {

    @Autowired
    private ILecturaPildoraDAO lecturaDAO;

    @Autowired
    private IRespuestaRetoDAO respuestaDAO;

    @Autowired
    private IRetoDAO retoDAO;

    @Autowired
    private InterruptorRetos retos;

    /** {@code leidas} incluye las hechas; una leída que no está hecha tiene el reto pendiente. */
    public record Progreso(Set<Integer> leidas, Set<Integer> hechas) {}

    public Progreso progreso(int usuarioId) {
        Set<Integer> leidas = lecturaDAO.findPildorasLeidas(usuarioId);
        if (!retos.activos()) {
            return new Progreso(leidas, new HashSet<>(leidas));
        }
        Set<Integer> contestadas = respuestaDAO.findPildorasConInmediatoContestado(usuarioId);
        Set<Integer> conInmediato = retoDAO.findPildorasConInmediatoActivo();
        Set<Integer> hechas = new HashSet<>();
        for (Integer id : leidas) {
            // Sin reto inmediato no hay nada que contestar: con leerla basta.
            if (contestadas.contains(id) || !conInmediato.contains(id)) {
                hechas.add(id);
            }
        }
        return new Progreso(leidas, hechas);
    }

    public boolean estaHecha(int usuarioId, int pildoraId) {
        return progreso(usuarioId).hechas().contains(pildoraId);
    }
}
