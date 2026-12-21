package com.norday.conocimiento.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.ZonaUsuarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * El "ahora" de Conocimiento, en un solo sitio para que los tests lo fijen
 * (basta con {@link #ahora()}: lo demás sale de él). Los instantes se guardan
 * en UTC; los días son los del usuario, en su zona.
 */
@Component
public class RelojConocimiento {

    @Autowired
    private ZonaUsuarioService zonaUsuarioService;

    public Instant ahora() {
        return Instant.now();
    }

    /** Ahora, como se guarda: UTC y con microsegundos, que es lo que guarda Postgres. */
    public LocalDateTime ahoraUtc() {
        return LocalDateTime.ofInstant(ahora(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    public LocalDate hoyDe(Usuario usuario) {
        return diaDe(ahora(), usuario);
    }

    /** El día del usuario en ese instante. */
    public LocalDate diaDe(Instant instante, Usuario usuario) {
        return instante.atZone(zonaUsuarioService.zonaDe(usuario)).toLocalDate();
    }

    /** El día del usuario en ese instante, dado en UTC como se guarda. */
    public LocalDate diaDe(LocalDateTime utc, Usuario usuario) {
        return diaDe(utc.toInstant(ZoneOffset.UTC), usuario);
    }

    /** El instante, en UTC, en que empieza ese día para el usuario. */
    public LocalDateTime inicioDeDiaUtc(LocalDate dia, Usuario usuario) {
        return LocalDateTime.ofInstant(dia.atStartOfDay(zonaUsuarioService.zonaDe(usuario)).toInstant(),
                ZoneOffset.UTC);
    }
}
