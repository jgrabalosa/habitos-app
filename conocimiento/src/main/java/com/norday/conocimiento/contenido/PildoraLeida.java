package com.norday.conocimiento.contenido;

import com.norday.conocimiento.model.TipoPildora;

import java.util.List;

/**
 * Una píldora ya leída. {@code fichero} es relativo a la carpeta. Lo opcional
 * que falta es null (también {@code audio}); las listas nunca lo son.
 * {@code aplicarHoy} sale de la tarjeta final.
 */
public record PildoraLeida(String fichero, String codigo, int version, EstadoContenido estado, String rutaCodigo,
                           String ramaCodigo, int orden, int nivel, TipoPildora tipo, String hilo, String titulo,
                           String gancho, int minutos, String licencia, String estructura, String visual,
                           boolean aplicarHoy, String mito, String hechoPor, String juicio, String imagenUrl,
                           List<String> fuentes, List<String> autores, AudioLeido audio,
                           List<TarjetaLeida> tarjetas, List<RetoLeido> retos) {}
