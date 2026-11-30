package com.norday.conocimiento.model;

import jakarta.persistence.*;

/**
 * Un libro o fuente de una píldora, para el botón de fuentes (tabla
 * pildora_fuente, V38). Una píldora de concepto junta ideas de varios autores,
 * así que tiene varias, en orden. Contenido del repo: el importador las rehace
 * al importar la píldora (borrar y hacer flush antes de insertar, por el
 * UNIQUE de (pildora_id, orden)).
 */
@Entity
@Table(name = "pildora_fuente",
        uniqueConstraints = @UniqueConstraint(name = "UK_pildora_fuente_orden",
                columnNames = {"pildora_id", "orden"}))
public class PildoraFuente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pildora_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_pildora_fuente_pildora"))
    private Pildora pildora;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fuente_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_pildora_fuente_fuente"))
    private Fuente fuente;

    /** Posición en el botón de fuentes, desde 1. */
    @Column(name = "orden", nullable = false)
    private int orden;

    // Constructor vacío — obligatorio para JPA
    public PildoraFuente() {}

    public PildoraFuente(Pildora pildora, Fuente fuente, int orden) {
        this.pildora = pildora;
        this.fuente = fuente;
        this.orden = orden;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public Pildora getPildora() { return pildora; }
    public void setPildora(Pildora pildora) { this.pildora = pildora; }

    public Fuente getFuente() { return fuente; }
    public void setFuente(Fuente fuente) { this.fuente = fuente; }

    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }

    @Override
    public String toString() {
        return "PildoraFuente{id=" + id + ", orden=" + orden + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return id == ((PildoraFuente) o).id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }
}
