package com.norday.core.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Una respuesta a «¿Cómo nos conociste?» (D-132, V51). Suelta a propósito:
 * no lleva el usuario, así que no es un dato de la persona (sin limpiador,
 * exportador ni fusionador). La fecha, en UTC.
 */
@Entity
@Table(name = "respuesta_como_conocio")
public class RespuestaComoConocio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "opcion", nullable = false, length = 20)
    private String opcion;

    @Column(name = "app", nullable = false, length = 30)
    private String app;

    @Column(name = "fecha", nullable = false)
    private LocalDateTime fecha;

    // Constructor vacío — obligatorio para JPA
    public RespuestaComoConocio() {}

    public RespuestaComoConocio(String opcion, String app, LocalDateTime fecha) {
        this.opcion = opcion;
        this.app = app;
        this.fecha = fecha;
    }

    public Long getId() { return id; }

    public String getOpcion() { return opcion; }

    public String getApp() { return app; }

    public LocalDateTime getFecha() { return fecha; }
}
