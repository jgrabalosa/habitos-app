package com.norday.conocimiento.model;

import com.norday.core.model.Usuario;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

/**
 * Lo de un usuario con un subtema (tabla usuario_temario, V54): si lo tiene
 * apagado en Match, hasta qué nivel se le ha abierto y cuántas medallas lleva.
 *
 * Sin fila: encendido, nivel 1 y ninguna. El nivel y las medallas solo suben:
 * lo abierto no se cierra y lo ganado no se quita, aunque el subtema crezca.
 */
@Entity
@Table(name = "usuario_temario",
        uniqueConstraints = @UniqueConstraint(name = "UK_usuario_temario", columnNames = {"usuario_id", "temario_id"}))
public class UsuarioTemario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_usuario_temario_usuario"))
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "temario_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_usuario_temario_temario"))
    private Temario temario;

    @ColumnDefault("false")
    @Column(name = "apagado", nullable = false)
    private boolean apagado = false;

    @ColumnDefault("1")
    @Column(name = "nivel_abierto", nullable = false)
    private int nivelAbierto = 1;

    /** De 0 a 4. */
    @ColumnDefault("0")
    @Column(name = "medallas", nullable = false)
    private int medallas = 0;

    // Constructor vacío — obligatorio para JPA
    public UsuarioTemario() {}

    public UsuarioTemario(Usuario usuario, Temario temario) {
        this.usuario = usuario;
        this.temario = temario;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }

    public Temario getTemario() { return temario; }
    public void setTemario(Temario temario) { this.temario = temario; }

    public boolean isApagado() { return apagado; }
    public void setApagado(boolean apagado) { this.apagado = apagado; }

    public int getNivelAbierto() { return nivelAbierto; }
    public void setNivelAbierto(int nivelAbierto) { this.nivelAbierto = nivelAbierto; }

    public int getMedallas() { return medallas; }
    public void setMedallas(int medallas) { this.medallas = medallas; }

    @Override
    public String toString() {
        return "UsuarioTemario{id=" + id + ", apagado=" + apagado + ", nivelAbierto=" + nivelAbierto
                + ", medallas=" + medallas + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UsuarioTemario that = (UsuarioTemario) o;
        return id == that.id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }
}
