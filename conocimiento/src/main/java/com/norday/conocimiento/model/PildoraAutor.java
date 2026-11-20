package com.norday.conocimiento.model;

import jakarta.persistence.*;

/**
 * Un autor citado en una píldora que no tiene libro propio entre sus fuentes
 * (tabla pildora_autor, V38): p. ej. Séneca citado por Mulligan. Solo el
 * nombre, en orden, para el botón de fuentes.
 */
@Entity
@Table(name = "pildora_autor",
        uniqueConstraints = @UniqueConstraint(name = "UK_pildora_autor_orden",
                columnNames = {"pildora_id", "orden"}))
public class PildoraAutor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pildora_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_pildora_autor_pildora"))
    private Pildora pildora;

    @Column(name = "nombre", nullable = false, length = 200)
    private String nombre;

    /** Posición en el botón de fuentes, desde 1. */
    @Column(name = "orden", nullable = false)
    private int orden;

    // Constructor vacío — obligatorio para JPA
    public PildoraAutor() {}

    public PildoraAutor(Pildora pildora, String nombre, int orden) {
        this.pildora = pildora;
        this.nombre = nombre;
        this.orden = orden;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public Pildora getPildora() { return pildora; }
    public void setPildora(Pildora pildora) { this.pildora = pildora; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }

    @Override
    public String toString() {
        return "PildoraAutor{id=" + id + ", nombre='" + nombre + "', orden=" + orden + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return id == ((PildoraAutor) o).id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }
}
