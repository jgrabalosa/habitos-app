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
import com.norday.core.repository.IUsuarioDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
    @Autowired private LogrosSubtemas logrosSubtemas;
    @Autowired private IUsuarioDAO usuarioDAO;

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
        return montar(datos(usuarioId), leidas);
    }

    /** Lo que hace falta para montar los subtemas, leído una vez. */
    private record Datos(List<Temario> temarios, Map<Integer, List<Pildora>> pildoras,
                         Map<Integer, UsuarioTemario> filas) {}

    private Datos datos(int usuarioId) {
        Map<Integer, List<Pildora>> pildoras = new HashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            pildoras.computeIfAbsent(pildora.getTemario().getTemarioId(), t -> new ArrayList<>()).add(pildora);
        }
        List<Temario> temarios = temarioDAO.findActivos(null).stream()
                .filter(t -> pildoras.containsKey(t.getTemarioId())).toList();
        return new Datos(temarios, pildoras, filasDe(usuarioId));
    }

    private static List<Subtema> montar(Datos datos, Set<Integer> leidas) {
        // Si los únicos que tenía encendidos se han retirado, valen todos: Match no se queda vacío.
        boolean ninguno = datos.temarios().stream().allMatch(t -> apagado(datos.filas().get(t.getTemarioId())));
        List<Subtema> subtemas = new ArrayList<>();
        for (Temario temario : datos.temarios()) {
            UsuarioTemario fila = datos.filas().get(temario.getTemarioId());
            subtemas.add(subtema(temario, datos.pildoras().get(temario.getTemarioId()), leidas,
                    ninguno || !apagado(fila), fila));
        }
        return subtemas;
    }

    /**
     * Lo que cambia en un subtema al terminar una lectura.
     *
     * @param medallas   los cuartos que ha ganado con ella, de menor a mayor.
     * @param hanSalido  si ha abierto un nivel con píldoras que aún no tiene.
     * @param logros     los códigos de los logros que le han dado esas medallas.
     */
    public record Avance(Subtema subtema, List<Integer> medallas, boolean hanSalido, List<String> logros) {}

    /** {@link #ponerAlDia} para un usuario suelto, con su transacción y su bloqueo. */
    @Transactional
    public void ponerAlDiaDe(int usuarioId) {
        if (usuarioDAO.bloquear(usuarioId)) {
            ponerAlDia(usuarioDAO.findById(usuarioId), null, Set.of());
        }
    }

    /**
     * Guarda lo que ya está abierto y ganado, para que no se pierda si los
     * subtemas crecen, y da los logros de esas medallas. Mira todos y no solo
     * el de la lectura: al juntar un invitado con una cuenta pueden haber subido
     * varios de golpe.
     *
     * Quien llama tiene la transacción abierta y el usuario bloqueado: dos
     * lecturas a la vez no pueden dar la misma medalla.
     *
     * @param temarioId el subtema de la píldora que acaba de leer, o null.
     * @param antes     las que había leído antes de ella.
     * @return lo que cambia en ese subtema; null si no es ninguno de los activos.
     */
    @Transactional
    public Avance ponerAlDia(Usuario usuario, Integer temarioId, Set<Integer> antes) {
        int usuarioId = usuario.getUsuarioId();
        Datos datos = datos(usuarioId);
        Set<Integer> leidas = lecturaDAO.findPildorasLeidas(usuarioId);
        // Antes de guardar nada: es lo que tenía al empezar.
        Subtema elDeAntes = temarioId == null ? null : buscar(montar(datos, antes), temarioId);
        List<Subtema> ahora = montar(datos, leidas);
        for (Subtema subtema : ahora) {
            UsuarioTemario fila = datos.filas().get(subtema.id());
            boolean hayQueGuardar = fila == null ? subtema.nivel() > 1 || subtema.medallas() > 0
                    : subtema.nivel() > fila.getNivelAbierto() || subtema.medallas() > fila.getMedallas();
            if (!hayQueGuardar) {
                continue;
            }
            if (fila == null) {
                fila = new UsuarioTemario(usuario, subtema.temario());
                usuarioTemarioDAO.save(fila);
            }
            fila.setNivelAbierto(subtema.nivel());
            fila.setMedallas(subtema.medallas());
            usuarioTemarioDAO.update(fila);
        }
        Map<Integer, Integer> ganadas = new LinkedHashMap<>();
        ahora.forEach(s -> ganadas.put(s.id(), s.medallas()));
        List<String> logros = logrosSubtemas.conceder(usuario, ganadas);
        if (elDeAntes == null) {
            return null;
        }
        Subtema despues = buscar(ahora, temarioId);
        List<Integer> medallas = ReglasSubtema.cuartos(despues.total()).stream()
                .filter(c -> c > elDeAntes.medallas() && c <= despues.medallas()).toList();
        boolean hanSalido = despues.activas().stream()
                .anyMatch(p -> p.getNivel() > elDeAntes.nivel() && p.getNivel() <= despues.nivel()
                        && !leidas.contains(p.getPildoraId()));
        return new Avance(despues, medallas, hanSalido, logros);
    }

    private static Subtema buscar(List<Subtema> subtemas, int id) {
        return subtemas.stream().filter(s -> s.id() == id).findFirst().orElse(null);
    }

    private static Subtema subtema(Temario temario, List<Pildora> activas, Set<Integer> leidas, boolean elegido,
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
