package com.norday.conocimiento;

import com.norday.conocimiento.model.NivelRuta;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.service.CandadoNiveles;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CandadoNivelesTest {

    private int siguienteId = 1;

    @Test
    void necesariasEsLaMitadHaciaArribaConMinimoDeTresYTopeEnElTotal() {
        assertEquals(0, CandadoNiveles.necesarias(0));
        assertEquals(1, CandadoNiveles.necesarias(1));
        assertEquals(2, CandadoNiveles.necesarias(2));
        assertEquals(3, CandadoNiveles.necesarias(3));
        assertEquals(3, CandadoNiveles.necesarias(5));
        assertEquals(3, CandadoNiveles.necesarias(6));
        assertEquals(4, CandadoNiveles.necesarias(7));
        assertEquals(4, CandadoNiveles.necesarias(8));
    }

    @Test
    void elSegundoNivelSeAbreConTresDeCuatro() {
        List<Pildora> ruta = new ArrayList<>(pildoras(1, 4));
        ruta.addAll(pildoras(2, 1));
        List<Integer> nivelUno = ids(ruta, 1);

        NivelRuta cerrado = calcular(ruta, Set.of()).get(1);
        assertFalse(cerrado.abierto());
        assertEquals(3, cerrado.faltan());

        assertEquals(1, calcular(ruta, Set.copyOf(nivelUno.subList(0, 2))).get(1).faltan());

        NivelRuta abierto = calcular(ruta, Set.copyOf(nivelUno.subList(0, 3))).get(1);
        assertTrue(abierto.abierto());
        assertEquals(0, abierto.faltan());
    }

    @Test
    void unNivelVacioNoBloqueaAlSiguiente() {
        List<Pildora> ruta = new ArrayList<>(pildoras(1, 4));
        ruta.addAll(pildoras(3, 2));
        List<NivelRuta> niveles = calcular(ruta, Set.of());

        assertEquals(List.of(1, 3), niveles.stream().map(NivelRuta::nivel).toList());
        assertFalse(niveles.get(1).abierto());
        assertEquals(3, niveles.get(1).faltan());

        assertTrue(calcular(ruta, Set.copyOf(ids(ruta, 1).subList(0, 3))).get(1).abierto());
    }

    @Test
    void conElUnoCumplidoYElDosSinTocarElTresSigueCerradoYFaltanLasDelDos() {
        List<Pildora> ruta = new ArrayList<>(pildoras(1, 3));
        ruta.addAll(pildoras(2, 4));
        ruta.addAll(pildoras(3, 2));
        List<NivelRuta> niveles = calcular(ruta, Set.copyOf(ids(ruta, 1)));

        assertTrue(niveles.get(1).abierto());
        assertFalse(niveles.get(2).abierto());
        assertEquals(3, niveles.get(2).faltan());
    }

    @Test
    void unaRutaQueEmpiezaEnElDosTieneElDosAbierto() {
        List<NivelRuta> niveles = calcular(pildoras(2, 3), Set.of());
        assertEquals(1, niveles.size());
        assertTrue(niveles.get(0).abierto());
        assertEquals(0, niveles.get(0).faltan());
    }

    @Test
    void unaListaVaciaNoTieneNiveles() {
        assertTrue(calcular(List.of(), Set.of()).isEmpty());
    }

    @Test
    void lasHechasDeOtrasRutasNoCuentan() {
        List<Pildora> ruta = new ArrayList<>(pildoras(1, 3));
        ruta.addAll(pildoras(2, 1));
        List<Pildora> otra = pildoras(1, 3);
        NivelRuta dos = calcular(ruta, Set.copyOf(ids(otra, 1))).get(1);
        assertFalse(dos.abierto());
        assertEquals(0, calcular(ruta, Set.copyOf(ids(otra, 1))).get(0).hechas());
        assertEquals(3, dos.faltan());
    }

    private List<NivelRuta> calcular(List<Pildora> ruta, Set<Integer> hechas) {
        return CandadoNiveles.calcular(ruta, hechas);
    }

    private List<Pildora> pildoras(int nivel, int cuantas) {
        List<Pildora> lista = new ArrayList<>();
        for (int i = 0; i < cuantas; i++) {
            Pildora p = new Pildora();
            p.setPildoraId(siguienteId++);
            p.setNivel(nivel);
            lista.add(p);
        }
        return lista;
    }

    private List<Integer> ids(List<Pildora> ruta, int nivel) {
        return ruta.stream().filter(p -> p.getNivel() == nivel).map(Pildora::getPildoraId).toList();
    }
}
