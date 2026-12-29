package com.norday.conocimiento.service;

import java.util.UUID;
import java.util.regex.Pattern;

/** La clave con la que la app identifica una lectura o una respuesta. */
final class ClavesConocimiento {

    /** UUID en su forma canónica: UUID.fromString admite formas raras como "1-1-1-1-1". */
    private static final Pattern CANONICO =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private ClavesConocimiento() {}

    /** Null si no es un UUID canónico. */
    static UUID leer(String texto) {
        return texto == null || !CANONICO.matcher(texto.trim()).matches() ? null : UUID.fromString(texto.trim());
    }
}
