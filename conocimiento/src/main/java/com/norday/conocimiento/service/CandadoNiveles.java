package com.norday.conocimiento.service;

import com.norday.conocimiento.model.NivelRuta;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.Pildora;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** El candado suave de una ruta: qué niveles están abiertos. No guarda nada: se calcula al pedirlo. */
public final class CandadoNiveles {

    private CandadoNiveles() {}

    /** Cuántas hay que hacer de un nivel con {@code total} para abrir el siguiente. */
    public static int necesarias(int total) {
        return Math.min(total, Math.max(ParametrosConocimiento.MINIMO_PARA_ABRIR_NIVEL, (total + 1) / 2));
    }

    /**
     * Los niveles con píldoras, en orden. Cada uno depende del anterior que
     * tenga píldoras: un nivel vacío no bloquea a nadie. El primero siempre
     * está abierto.
     */
    public static List<NivelRuta> calcular(List<Pildora> deLaRuta, Set<Integer> hechas) {
        TreeMap<Integer, List<Pildora>> porNivel = new TreeMap<>();
        for (Pildora pildora : deLaRuta) {
            porNivel.computeIfAbsent(pildora.getNivel(), n -> new ArrayList<>()).add(pildora);
        }
        List<NivelRuta> niveles = new ArrayList<>();
        int faltan = 0;
        for (var entrada : porNivel.entrySet()) {
            List<Pildora> pildoras = entrada.getValue();
            int total = pildoras.size();
            int suyas = (int) pildoras.stream().filter(p -> hechas.contains(p.getPildoraId())).count();
            niveles.add(new NivelRuta(entrada.getKey(), faltan == 0, faltan, suyas, total, pildoras));
            faltan = Math.max(0, necesarias(total) - suyas);
        }
        return niveles;
    }
}
