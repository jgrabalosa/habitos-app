package com.norday.conocimiento.contenido;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Qué hizo una importación con cada tipo de cosa, y los avisos (los del lector y los de la carga). */
public record ResumenImportacion(Cuenta ramas, Cuenta fuentes, Cuenta rutas, Cuenta pildoras, Cuenta retos,
                                 List<Problema> avisos) {

    public record Cuenta(int creadas, int actualizadas, int retiradas, int sinCambios) {

        boolean hayCambios() {
            return creadas > 0 || actualizadas > 0 || retiradas > 0;
        }

        String texto() {
            return plural(creadas, "creada", "creadas") + ", " + plural(actualizadas, "actualizada", "actualizadas")
                    + ", " + plural(retiradas, "retirada", "retiradas") + ", " + sinCambios + " sin cambios";
        }

        private static String plural(int n, String uno, String varios) {
            return n + " " + (n == 1 ? uno : varios);
        }
    }

    /** Nada creado, actualizado ni retirado. */
    public boolean sinCambios() {
        return Stream.of(ramas, fuentes, rutas, pildoras, retos).noneMatch(Cuenta::hayCambios);
    }

    /** Una línea por tipo y los avisos debajo, para el log. */
    public String texto() {
        String lineas = Stream.of(
                        "Ramas: " + ramas.texto(),
                        "Fuentes: " + fuentes.texto(),
                        "Rutas: " + rutas.texto(),
                        "Píldoras: " + pildoras.texto(),
                        "Retos: " + retos.texto())
                .collect(Collectors.joining("\n"));
        return avisos.isEmpty() ? lineas
                : lineas + "\n" + avisos.stream().map(Problema::toString).collect(Collectors.joining("\n"));
    }
}
