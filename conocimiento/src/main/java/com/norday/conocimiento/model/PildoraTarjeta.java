package com.norday.conocimiento.model;

import jakarta.persistence.*;

/**
 * Una de las tarjetas de una píldora, que se leen una tras otra (tabla
 * pildora_tarjeta, V39), de los tipos de {@link TipoTarjeta}; cuántas, a gusto
 * de cada píldora. El gancho no es una tarjeta: vive en
 * {@link Pildora#getPreviewCorto()}. El visual, si lo hay, va como SVG en su
 * tarjeta; el de la apertura es la portada.
 *
 * Única por (píldora, orden). Al rehacer las tarjetas de una píldora hay que
 * borrar las viejas y hacer flush antes de insertar las nuevas: Hibernate
 * inserta antes de borrar y la restricción saltaría.
 */
@Entity
@Table(name = "pildora_tarjeta",
        uniqueConstraints = @UniqueConstraint(name = "UK_pildora_tarjeta_orden",
                columnNames = {"pildora_id", "orden"}))
public class PildoraTarjeta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pildora_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_pildora_tarjeta_pildora"))
    private Pildora pildora;

    /** Posición de la tarjeta, desde 1. */
    @Column(name = "orden", nullable = false)
    private int orden;

    /** Markdown corto, sin tope útil de longitud. */
    @Column(name = "texto", nullable = false, columnDefinition = "TEXT")
    private String texto;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoTarjeta tipo = TipoTarjeta.CONTENIDO;

    /** El dibujo de la tarjeta, en SVG; null si no lleva. */
    @Column(name = "visual_svg", columnDefinition = "TEXT")
    private String visualSvg;

    /** La animación (JSON de Lottie), solo junto a {@link #visualSvg}; null si no lleva (V53). */
    @Column(name = "visual_animado", columnDefinition = "TEXT")
    private String visualAnimado;

    // Constructor vacío — obligatorio para JPA
    public PildoraTarjeta() {}

    public PildoraTarjeta(Pildora pildora, int orden, String texto) {
        this(pildora, orden, texto, TipoTarjeta.CONTENIDO);
    }

    public PildoraTarjeta(Pildora pildora, int orden, String texto, TipoTarjeta tipo) {
        this.pildora = pildora;
        this.orden = orden;
        this.texto = texto;
        this.tipo = tipo;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public Pildora getPildora() { return pildora; }
    public void setPildora(Pildora pildora) { this.pildora = pildora; }

    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }

    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }

    public TipoTarjeta getTipo() { return tipo; }
    public void setTipo(TipoTarjeta tipo) { this.tipo = tipo; }

    public String getVisualSvg() { return visualSvg; }
    public void setVisualSvg(String visualSvg) { this.visualSvg = visualSvg; }

    public String getVisualAnimado() { return visualAnimado; }
    public void setVisualAnimado(String visualAnimado) { this.visualAnimado = visualAnimado; }

    @Override
    public String toString() {
        return "PildoraTarjeta{id=" + id + ", orden=" + orden + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PildoraTarjeta that = (PildoraTarjeta) o;
        return id == that.id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }
}
