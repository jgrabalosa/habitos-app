package com.norday.gamificacion.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Una comida que el usuario ha probado: cuándo fue la primera vez y cuántas
 * veces se la ha comido su mascota. Una fila por (usuario, producto).
 */
@Entity
@Table(name = "comida_probada")
@IdClass(ComidaProbada.Clave.class)
public class ComidaProbada {

    public static class Clave implements Serializable {
        private int usuarioId;
        private int productoId;

        public Clave() {}

        public Clave(int usuarioId, int productoId) {
            this.usuarioId = usuarioId;
            this.productoId = productoId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            Clave that = (Clave) o;
            return usuarioId == that.usuarioId && productoId == that.productoId;
        }

        @Override
        public int hashCode() {
            return Objects.hash(usuarioId, productoId);
        }
    }

    @Id
    @Column(name = "usuario_id")
    private int usuarioId;

    @Id
    @Column(name = "producto_id")
    private int productoId;

    @Column(name = "primera_vez", nullable = false)
    private Instant primeraVez;

    @Column(name = "veces", nullable = false)
    private int veces = 1;

    // Constructor vacío — obligatorio para JPA
    public ComidaProbada() {}

    public ComidaProbada(int usuarioId, int productoId, Instant primeraVez) {
        this.usuarioId = usuarioId;
        this.productoId = productoId;
        this.primeraVez = primeraVez;
        this.veces = 1;
    }

    public int getUsuarioId() { return usuarioId; }
    public int getProductoId() { return productoId; }

    public Instant getPrimeraVez() { return primeraVez; }
    public void setPrimeraVez(Instant primeraVez) { this.primeraVez = primeraVez; }

    public int getVeces() { return veces; }
    public void setVeces(int veces) { this.veces = veces; }
}
