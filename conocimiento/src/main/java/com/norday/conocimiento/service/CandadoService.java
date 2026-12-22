package com.norday.conocimiento.service;

import com.norday.conocimiento.model.NivelRuta;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.repository.IPildoraDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;

/** El candado de los niveles, para quien no tiene la ruta entera a mano. Las píldoras sueltas no tienen candado. */
@Service
public class CandadoService {

    @Autowired
    private IPildoraDAO pildoraDAO;

    /** Los ids de las píldoras activas que están en un nivel cerrado, de todas las rutas activas. */
    public Set<Integer> cerradas(Set<Integer> hechas) {
        Map<Integer, List<Pildora>> porRuta = new LinkedHashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            porRuta.computeIfAbsent(pildora.getTemario().getTemarioId(), t -> new ArrayList<>()).add(pildora);
        }
        Set<Integer> cerradas = new HashSet<>();
        for (List<Pildora> ruta : porRuta.values()) {
            for (NivelRuta nivel : CandadoNiveles.calcular(ruta, hechas)) {
                if (!nivel.abierto()) {
                    nivel.pildoras().forEach(p -> cerradas.add(p.getPildoraId()));
                }
            }
        }
        return cerradas;
    }

    /** Cuántas le faltan para abrir el nivel de esa píldora; 0 si ya está abierto o es suelta. */
    public int faltanPara(Pildora pildora, Set<Integer> hechas) {
        if (pildora.getTemario() == null || !pildora.getTemario().isActivo()) {
            return 0;
        }
        return CandadoNiveles.calcular(pildoraDAO.findActivasDeRuta(pildora.getTemario().getTemarioId()), hechas)
                .stream()
                .filter(nivel -> nivel.nivel() == pildora.getNivel())
                .mapToInt(NivelRuta::faltan)
                .findFirst().orElse(0);
    }
}
