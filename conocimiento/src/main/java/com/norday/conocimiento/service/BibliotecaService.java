package com.norday.conocimiento.service;

import com.norday.conocimiento.model.EstadoColeccion;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.ReglasSubtema;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.model.dto.BibliotecaDTO;
import com.norday.conocimiento.model.dto.BibliotecaDTO.Celda;
import com.norday.conocimiento.model.dto.BibliotecaDTO.Medalla;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.service.SubtemasService.Subtema;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/** La colección: cada subtema con lo leído, lo que espera y lo que falta por conseguir. Solo lee. */
@Service
public class BibliotecaService {

    @Autowired private SubtemasService subtemasService;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private IContenidoPildoraDAO contenidoDAO;

    @Transactional(readOnly = true)
    public BibliotecaDTO biblioteca(Usuario usuario) {
        int usuarioId = usuario.getUsuarioId();
        Set<Integer> leidas = lecturaDAO.findPildorasLeidas(usuarioId);
        Map<Integer, UsuarioPildora> filas = new HashMap<>();
        for (UsuarioPildora fila : usuarioPildoraDAO.findByUsuario(usuario)) {
            filas.put(fila.getPildora().getPildoraId(), fila);
        }
        List<Subtema> subtemas = subtemasService.de(usuarioId, leidas);
        List<Integer> porLeer = porLeer(subtemas, filas, leidas);
        // Lo que leyó y ya no se publica, por su subtema: se puede releer siempre.
        Map<Temario, List<Pildora>> retiradas = new LinkedHashMap<>();
        for (Pildora pildora : pildoraDAO.findLeidasRetiradas(usuarioId)) {
            retiradas.computeIfAbsent(pildora.getTemario(), t -> new ArrayList<>()).add(pildora);
        }
        Set<Integer> suyas = new HashSet<>(leidas);
        suyas.addAll(porLeer);
        Celdas celdas = new Celdas(leidas, new HashSet<>(porLeer), filas, contenidoDAO.findPortadas(suyas));

        Map<Integer, BibliotecaDTO.Tema> temas = new LinkedHashMap<>();
        for (Subtema s : subtemas) {
            List<Pildora> tambien = retiradas.remove(s.temario());
            List<Celda> pildoras = new ArrayList<>();
            if (tambien != null) {
                tambien.forEach(p -> pildoras.add(celdas.de(p, true)));
            }
            s.activas().forEach(p -> pildoras.add(celdas.de(p, p.getNivel() <= s.nivel())));
            pildoras.sort(Comparator.comparing(c -> EstadoColeccion.valueOf(c.estado())));
            List<Medalla> medallas = ReglasSubtema.cuartos(s.total()).stream()
                    .map(c -> new Medalla(c, ReglasSubtema.pildorasPara(c, s.total()), c <= s.medallas(),
                            LogrosSubtemas.codigo(s.id(), c))).toList();
            tema(temas, s.temario()).subtemas().add(new BibliotecaDTO.Subtema(s.id(), s.temario().getCodigo(),
                    s.temario().getTitulo(), s.elegido(), false, s.leidas(), s.total(), medallas, pildoras));
        }
        Map<Integer, UsuarioTemario> guardado = subtemasService.filasDe(usuarioId);
        retiradas.forEach((temario, pildoras) -> tema(temas, temario).subtemas().add(
                retirado(temario, pildoras.stream().map(p -> celdas.de(p, true)).toList(),
                        guardado.get(temario.getTemarioId()))));
        return new BibliotecaDTO(porLeer, List.copyOf(temas.values()));
    }

    /** La más reciente primero; solo las que se siguen publicando. */
    private static List<Integer> porLeer(List<Subtema> subtemas, Map<Integer, UsuarioPildora> filas,
                                         Set<Integer> leidas) {
        return subtemas.stream().flatMap(s -> s.activas().stream())
                .map(p -> filas.get(p.getPildoraId()))
                .filter(f -> f != null && f.getEstado() == EstadoPildora.EN_COLA
                        && !leidas.contains(f.getPildora().getPildoraId()))
                .sorted(Comparator.comparing(UsuarioPildora::getFechaUltimaInteraccion)
                        .thenComparing(UsuarioPildora::getId).reversed())
                .map(f -> f.getPildora().getPildoraId()).toList();
    }

    private static BibliotecaDTO.Tema tema(Map<Integer, BibliotecaDTO.Tema> temas, Temario temario) {
        return temas.computeIfAbsent(temario.getCategoria().getCategoriaId(),
                id -> BibliotecaDTO.Tema.de(temario.getCategoria(), new ArrayList<>()));
    }

    /** Las medallas que ganó, y ninguna por ganar. */
    private static BibliotecaDTO.Subtema retirado(Temario temario, List<Celda> pildoras, UsuarioTemario guardado) {
        List<Medalla> medallas = IntStream.rangeClosed(1, guardado == null ? 0 : guardado.getMedallas())
                .mapToObj(c -> new Medalla(c, pildoras.size(), true,
                        LogrosSubtemas.codigo(temario.getTemarioId(), c))).toList();
        return new BibliotecaDTO.Subtema(temario.getTemarioId(), temario.getCodigo(), temario.getTitulo(), false,
                true, pildoras.size(), pildoras.size(), medallas, pildoras);
    }

    /** Lo que hace falta para montar cada celda. */
    private record Celdas(Set<Integer> leidas, Set<Integer> porLeer, Map<Integer, UsuarioPildora> filas,
                          Map<Integer, String> portadas) {

        private Celda de(Pildora pildora, boolean abierta) {
            int id = pildora.getPildoraId();
            boolean leida = leidas.contains(id);
            if (!leida && !porLeer.contains(id)) {
                return new Celda(id, EstadoColeccion.TAPADA.name(), abierta, null, null, false, null, null);
            }
            UsuarioPildora fila = filas.get(id);
            return new Celda(id, (leida ? EstadoColeccion.LEIDA : EstadoColeccion.POR_LEER).name(), true,
                    pildora.getTitulo(), pildora.getMinutos(), fila != null && fila.isGuardada(),
                    pildora.getVersion(), portadas.get(id));
        }
    }
}
