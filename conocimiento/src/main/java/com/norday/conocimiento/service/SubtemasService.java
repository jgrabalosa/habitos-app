package com.norday.conocimiento.service;

import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.ReglasSubtema;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.ITemarioDAO;
import com.norday.conocimiento.repository.IUsuarioTemarioDAO;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cómo va un usuario en cada subtema (en la base, temario): lo que miran Match,
 * la Biblioteca, «Tus temas» y el final de una píldora. Una sola cuenta para
 * todos: aquí se decide qué está abierto y qué medallas tiene.
 */
@Service
public class SubtemasService {

    @Autowired private ITemarioDAO temarioDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IUsuarioTemarioDAO usuarioTemarioDAO;

    /**
     * Un subtema para un usuario.
     *
     * @param activas  sus píldoras activas, por nivel y orden: las de los niveles
     *                 cerrados, también.
     * @param elegido  si quiere que le salga en Match.
     * @param leidas   cuántas de las activas ha leído.
     * @param nivel    hasta qué nivel está abierto: el mayor entre lo guardado y lo que toca.
     * @param medallas cuántas lleva, de 0 a 4: igual, el mayor de los dos.
     */
    public record Subtema(Temario temario, List<Pildora> activas, boolean elegido, int leidas, int nivel,
                          int medallas) {

        public int id() {
            return temario.getTemarioId();
        }

        public int total() {
            return activas.size();
        }
    }

    /** Los activos con alguna píldora activa, por orden de tema y de subtema, con su tema cargado. */
    @Transactional(readOnly = true)
    public List<Subtema> de(Usuario usuario) {
        return de(usuario.getUsuarioId(), lecturaDAO.findPildorasLeidas(usuario.getUsuarioId()));
    }

    /** Lo mismo, con esas píldoras leídas. */
    @Transactional(readOnly = true)
    public List<Subtema> de(int usuarioId, Set<Integer> leidas) {
        Map<Integer, List<Pildora>> pildoras = new HashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            pildoras.computeIfAbsent(pildora.getTemario().getTemarioId(), t -> new ArrayList<>()).add(pildora);
        }
        Map<Integer, UsuarioTemario> filas = filasDe(usuarioId);
        List<Temario> temarios = temarioDAO.findActivos(null).stream()
                .filter(t -> pildoras.containsKey(t.getTemarioId())).toList();
        // Si los únicos que tenía encendidos se han retirado, valen todos: Match no se queda vacío.
        boolean ninguno = temarios.stream().allMatch(t -> apagado(filas.get(t.getTemarioId())));
        List<Subtema> subtemas = new ArrayList<>();
        for (Temario temario : temarios) {
            UsuarioTemario fila = filas.get(temario.getTemarioId());
            subtemas.add(subtema(temario, pildoras.get(temario.getTemarioId()), leidas,
                    ninguno || !apagado(fila), fila));
        }
        return subtemas;
    }

    private Subtema subtema(Temario temario, List<Pildora> activas, Set<Integer> leidas, boolean elegido,
                            UsuarioTemario fila) {
        int cuantas = (int) activas.stream().filter(p -> leidas.contains(p.getPildoraId())).count();
        int nivel = ReglasSubtema.nivelAbierto(deNivel(activas, 1), deNivel(activas, 2), cuantas);
        int medallas = ReglasSubtema.medallas(activas.size(), cuantas);
        return new Subtema(temario, activas, elegido, cuantas,
                fila == null ? nivel : Math.max(nivel, fila.getNivelAbierto()),
                fila == null ? medallas : Math.max(medallas, fila.getMedallas()));
    }

    /** Los ids de las píldoras activas que están en un nivel sin abrir. */
    @Transactional(readOnly = true)
    public Set<Integer> cerradas(int usuarioId, Set<Integer> leidas) {
        Set<Integer> cerradas = new HashSet<>();
        for (Subtema subtema : de(usuarioId, leidas)) {
            for (Pildora pildora : subtema.activas()) {
                if (pildora.getNivel() > subtema.nivel()) cerradas.add(pildora.getPildoraId());
            }
        }
        return cerradas;
    }

    /**
     * Cuántas más de su subtema hay que leer para que le salga esa píldora; 0 si
     * ya está abierta. Una suelta (sin subtema, o de uno retirado) lo está siempre.
     */
    @Transactional(readOnly = true)
    public int faltanPara(Usuario usuario, Pildora pildora) {
        if (pildora.getTemario() == null) {
            return 0;
        }
        return de(usuario).stream()
                .filter(s -> s.id() == pildora.getTemario().getTemarioId() && pildora.getNivel() > s.nivel())
                .mapToInt(s -> ReglasSubtema.pildorasParaNivel(pildora.getNivel(), deNivel(s.activas(), 1),
                        deNivel(s.activas(), 2)) - s.leidas())
                .findFirst().orElse(0);
    }

    /** Lo guardado de cada subtema, por su id. */
    public Map<Integer, UsuarioTemario> filasDe(int usuarioId) {
        Map<Integer, UsuarioTemario> filas = new HashMap<>();
        for (UsuarioTemario fila : usuarioTemarioDAO.findByUsuario(usuarioId)) {
            filas.put(fila.getTemario().getTemarioId(), fila);
        }
        return filas;
    }

    private static boolean apagado(UsuarioTemario fila) {
        return fila != null && fila.isApagado();
    }

    private static int deNivel(List<Pildora> pildoras, int nivel) {
        return (int) pildoras.stream().filter(p -> p.getNivel() == nivel).count();
    }
}
