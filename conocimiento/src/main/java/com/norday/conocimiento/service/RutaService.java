package com.norday.conocimiento.service;

import com.norday.conocimiento.model.NivelRuta;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.dto.NivelDTO;
import com.norday.conocimiento.model.dto.PildoraResumenDTO;
import com.norday.conocimiento.model.dto.RutaDTO;
import com.norday.conocimiento.model.dto.RutaDetalleDTO;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.ITemarioDAO;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Las rutas con el progreso del usuario. En la base se llaman temarios. */
@Service
@Transactional(readOnly = true)
public class RutaService {

    @Autowired private ITemarioDAO temarioDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private IContenidoPildoraDAO contenidoDAO;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private ResumenPildoraService resumenService;
    @Autowired private TextosService textosService;

    /** Las activas con alguna píldora activa, ordenadas; {@code ramaId} null = de todas las ramas. */
    public List<RutaDTO> rutas(Usuario usuario, Integer ramaId) {
        Set<Integer> hechas = hechasService.progreso(usuario.getUsuarioId()).hechas();
        Map<Integer, int[]> cuentas = new HashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            int[] cuenta = cuentas.computeIfAbsent(pildora.getTemario().getTemarioId(), t -> new int[2]);
            cuenta[1]++;
            if (hechas.contains(pildora.getPildoraId())) {
                cuenta[0]++;
            }
        }
        Map<Integer, String> portadas = contenidoDAO.findPortadasDeRutas(cuentas.keySet());
        List<RutaDTO> rutas = new ArrayList<>();
        for (Temario temario : temarioDAO.findActivos(ramaId)) {
            int[] cuenta = cuentas.get(temario.getTemarioId());
            if (cuenta != null) {
                rutas.add(new RutaDTO(temario.getTemarioId(), temario.getCodigo(), temario.getTitulo(),
                        temario.getDescripcion(), temario.getCategoria().getCategoriaId(), cuenta[0], cuenta[1],
                        portadas.get(temario.getTemarioId())));
            }
        }
        return rutas;
    }

    public RutaDetalleDTO ruta(Usuario usuario, int id) {
        Temario temario = temarioDAO.findById(id);
        if (temario == null || !temario.isActivo()) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.ruta.no.encontrada", usuario));
        }
        List<Pildora> pildoras = pildoraDAO.findActivasDeRuta(id);
        Map<Integer, PildoraResumenDTO> resumenes = new HashMap<>();
        for (PildoraResumenDTO resumen : resumenService.resumenes(usuario, pildoras)) {
            resumenes.put(resumen.id(), resumen);
        }
        Set<Integer> hechas = hechasService.progreso(usuario.getUsuarioId()).hechas();
        List<NivelDTO> niveles = new ArrayList<>();
        int hechasRuta = 0;
        for (NivelRuta nivel : CandadoNiveles.calcular(pildoras, hechas)) {
            hechasRuta += nivel.hechas();
            niveles.add(new NivelDTO(nivel.nivel(), nivel.abierto(), nivel.faltan(), nivel.hechas(), nivel.total(),
                    nivel.pildoras().stream().map(p -> resumenes.get(p.getPildoraId())).toList()));
        }
        return new RutaDetalleDTO(temario.getTemarioId(), temario.getCodigo(), temario.getTitulo(),
                temario.getDescripcion(), temario.getCategoria().getCategoriaId(), hechasRuta, pildoras.size(),
                contenidoDAO.findPortadasDeRutas(List.of(id)).get(id), niveles);
    }
}
