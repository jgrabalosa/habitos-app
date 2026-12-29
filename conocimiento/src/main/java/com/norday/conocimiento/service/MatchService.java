package com.norday.conocimiento.service;

import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.FinMatch;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.dto.CuentaSubtemaDTO;
import com.norday.conocimiento.model.dto.MatchDTO;
import com.norday.conocimiento.model.dto.PildoraResumenDTO;
import com.norday.conocimiento.model.dto.TarjetaMatchDTO;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.service.SubtemasService.Subtema;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.norday.conocimiento.model.ParametrosConocimiento.PILDORAS_POR_MATCH;

/**
 * Match: qué píldoras se le enseñan a continuación. Las que aún no tiene (ni
 * leídas ni por leer), de lo que tiene abierto en los subtemas elegidos, al
 * azar. Las que apartó vuelven cuando se acaban las demás, primero la que
 * apartó hace más tiempo. Solo lee.
 */
@Service
public class MatchService {

    @Autowired private SubtemasService subtemasService;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IContenidoPildoraDAO contenidoDAO;
    @Autowired private ResumenPildoraService resumenService;
    @Autowired private SorteoConocimiento sorteo;

    /**
     * @param subtemaId solo ese subtema, lo tenga encendido o no; null, los elegidos.
     * @param excluir   las que la app ya tiene en la mano o acaba de decidir.
     */
    @Transactional(readOnly = true)
    public MatchDTO siguientes(Usuario usuario, Integer subtemaId, Collection<Integer> excluir) {
        Reparto reparto = repartir(usuario, subtemaId);
        Set<Integer> fuera = excluir == null ? Set.of() : new HashSet<>(excluir);
        List<Pildora> elegidas = reparto.elegibles().stream()
                .filter(p -> !fuera.contains(p.getPildoraId())).limit(PILDORAS_POR_MATCH).toList();
        FinMatch fin = reparto.elegibles().isEmpty() ? fin(reparto, subtemaId) : null;
        return new MatchDTO(tarjetas(usuario, elegidas, reparto.subtemas()), fin == null ? null : fin.name(),
                reparto.porLeer(), reparto.hayMas());
    }

    /** Las que le pueden salir de los subtemas elegidos, ya en su orden. */
    @Transactional(readOnly = true)
    public List<Pildora> elegibles(Usuario usuario) {
        return repartir(usuario, null).elegibles();
    }

    /** {@code porLeerAqui} y {@code cerradas}, de los subtemas que se miran; {@code porLeer}, de todos. */
    private record Reparto(List<Subtema> subtemas, List<Pildora> elegibles, int cerradas, int porLeerAqui,
                           int porLeer, boolean hayMas) {}

    private Reparto repartir(Usuario usuario, Integer subtemaId) {
        Set<Integer> leidas = lecturaDAO.findPildorasLeidas(usuario.getUsuarioId());
        Map<Integer, UsuarioPildora> filas = new HashMap<>();
        for (UsuarioPildora fila : usuarioPildoraDAO.findByUsuario(usuario)) {
            filas.put(fila.getPildora().getPildoraId(), fila);
        }
        List<Subtema> subtemas = subtemasService.de(usuario.getUsuarioId(), leidas);
        List<Pildora> nuevas = new ArrayList<>();
        List<Pildora> apartadas = new ArrayList<>();
        int cerradas = 0;
        int porLeerAqui = 0;
        int porLeer = 0;
        boolean hayMas = false;
        for (Subtema subtema : subtemas) {
            boolean aqui = subtemaId == null ? subtema.elegido() : subtema.id() == subtemaId;
            for (Pildora pildora : subtema.activas()) {
                UsuarioPildora fila = filas.get(pildora.getPildoraId());
                if (leidas.contains(pildora.getPildoraId())) {
                    continue;
                }
                if (fila != null && fila.getEstado() == EstadoPildora.EN_COLA) {
                    porLeer++;
                    if (aqui) porLeerAqui++;
                } else if (!aqui) {
                    hayMas = true;
                } else if (pildora.getNivel() > subtema.nivel()) {
                    cerradas++;
                } else if (fila != null && fila.getEstado() == EstadoPildora.DESCARTADA) {
                    apartadas.add(pildora);
                } else {
                    nuevas.add(pildora);
                }
            }
        }
        sorteo.barajar(nuevas);
        apartadas.sort(Comparator
                .comparing((Pildora p) -> filas.get(p.getPildoraId()).getFechaUltimaInteraccion())
                .thenComparing(Pildora::getPildoraId));
        nuevas.addAll(apartadas);
        return new Reparto(subtemas, nuevas, cerradas, porLeerAqui, porLeer, hayMas);
    }

    /**
     * Con cerradas siempre queda alguna por leer: para abrir el nivel siguiente
     * nunca hacen falta más de las que ya han salido.
     */
    private static FinMatch fin(Reparto reparto, Integer subtemaId) {
        if (reparto.subtemas().isEmpty()) return FinMatch.SIN_PILDORAS;
        if (reparto.cerradas() > 0) return FinMatch.CERRADAS;
        if (subtemaId != null) return FinMatch.SUBTEMA;
        return reparto.porLeerAqui() > 0 ? FinMatch.POR_LEER : FinMatch.TODO_LEIDO;
    }

    private List<TarjetaMatchDTO> tarjetas(Usuario usuario, List<Pildora> pildoras, List<Subtema> subtemas) {
        List<Integer> ids = pildoras.stream().map(Pildora::getPildoraId).toList();
        Map<Integer, String> portadas = contenidoDAO.findPortadas(ids);
        Map<Integer, Fuente> fuentes = contenidoDAO.findPrimerasFuentes(ids);
        Map<Integer, CuentaSubtemaDTO> cuentas = new HashMap<>();
        for (Subtema subtema : subtemas) {
            cuentas.put(subtema.id(), CuentaSubtemaDTO.de(subtema));
        }
        List<TarjetaMatchDTO> tarjetas = new ArrayList<>();
        for (PildoraResumenDTO resumen : resumenService.resumenes(usuario, pildoras)) {
            Fuente fuente = fuentes.get(resumen.id());
            tarjetas.add(new TarjetaMatchDTO(resumen, fuente == null ? null : fuente.getTitulo(),
                    fuente == null ? null : fuente.getAutor(), portadas.get(resumen.id()),
                    cuentas.get(resumen.ruta().id())));
        }
        return tarjetas;
    }
}
