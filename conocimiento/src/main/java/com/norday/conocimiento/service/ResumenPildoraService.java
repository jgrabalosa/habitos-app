package com.norday.conocimiento.service;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.EstadoResumen;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.dto.PildoraResumenDTO;
import com.norday.conocimiento.model.dto.RamaDTO;
import com.norday.conocimiento.model.dto.RutaMinimaDTO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.service.PildorasHechasService.Progreso;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Convierte píldoras en lo que pintan las listas. Las consultas, una vez por lista y no por píldora. */
@Service
public class ResumenPildoraService {

    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private SubtemasService subtemasService;

    /** En el mismo orden en que llegan. */
    @Transactional(readOnly = true)
    public List<PildoraResumenDTO> resumenes(Usuario usuario, List<Pildora> pildoras) {
        if (pildoras.isEmpty()) {
            return List.of();
        }
        Progreso progreso = hechasService.progreso(usuario.getUsuarioId());
        Set<Integer> cerradas = subtemasService.cerradas(usuario.getUsuarioId(), progreso.leidas());
        Map<Integer, UsuarioPildora> filas = new HashMap<>();
        for (UsuarioPildora fila : usuarioPildoraDAO.findByUsuario(usuario)) {
            filas.put(fila.getPildora().getPildoraId(), fila);
        }
        Map<Integer, Categoria> ramas = new HashMap<>();
        for (PildoraCategoria principal : pildoraDAO.findPrincipales(
                pildoras.stream().map(Pildora::getPildoraId).toList())) {
            ramas.put(principal.getPildora().getPildoraId(), principal.getCategoria());
        }
        List<PildoraResumenDTO> resumenes = new ArrayList<>();
        for (Pildora pildora : pildoras) {
            int id = pildora.getPildoraId();
            UsuarioPildora fila = filas.get(id);
            Temario ruta = pildora.getTemario() != null && pildora.getTemario().isActivo()
                    ? pildora.getTemario() : null;
            resumenes.add(new PildoraResumenDTO(id, pildora.getTitulo(), pildora.getPreviewCorto(),
                    pildora.getNivel(), pildora.getMinutos(), pildora.getImagenUrl(), RamaDTO.de(ramas.get(id)),
                    ruta == null ? null : new RutaMinimaDTO(ruta.getTemarioId(), ruta.getTitulo()),
                    estado(id, progreso, cerradas, fila).name(), fila != null && fila.isGuardada(),
                    pildora.getVersion()));
        }
        return resumenes;
    }

    /** La rama principal de una píldora, montada igual que en el resumen. Null si no tiene. */
    @Transactional(readOnly = true)
    public RamaDTO rama(Pildora pildora) {
        List<PildoraCategoria> principales = pildoraDAO.findPrincipales(List.of(pildora.getPildoraId()));
        return RamaDTO.de(principales.isEmpty() ? null : principales.get(0).getCategoria());
    }

    public PildoraResumenDTO resumen(Usuario usuario, Pildora pildora) {
        return resumenes(usuario, List.of(pildora)).get(0);
    }

    /** Lo leído y lo «por leer» van antes que el candado: ya son suyas y se abren siempre. */
    private static EstadoResumen estado(int id, Progreso progreso, Set<Integer> cerradas, UsuarioPildora fila) {
        if (progreso.hechas().contains(id)) return EstadoResumen.HECHA;
        if (progreso.leidas().contains(id)) return EstadoResumen.FALTA_RETO;
        if (fila != null && fila.getEstado() == EstadoPildora.EN_COLA) return EstadoResumen.EN_COLA;
        if (cerradas.contains(id)) return EstadoResumen.BLOQUEADA;
        return EstadoResumen.NUEVA;
    }
}
