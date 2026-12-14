package com.norday.core.model;

import jakarta.persistence.*;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Una app del ecosistema que usa un usuario: desde qué día y hasta cuál. Una
 * fila por (usuario, app). Los días son los del reloj del servidor en UTC.
 *
 * La escribe UsoAppService con una sentencia nativa (upsert); esta entidad
 * sirve para leer y para que el esquema de los tests lleve la clave ajena.
 */
@Entity
@Table(name = "usuario_app")
@IdClass(UsoApp.Clave.class)
public class UsoApp {

    @Id
    @Column(name = "usuario_id", nullable = false)
    private int usuarioId;

    @Id
    @Column(name = "app", nullable = false, length = 30)
    private String app;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "FK_usuario_app_usuario"))
    private Usuario usuario;

    @Column(name = "primer_uso", nullable = false)
    private LocalDate primerUso;

    @Column(name = "ultimo_uso", nullable = false)
    private LocalDate ultimoUso;

    // Constructor vacío — obligatorio para JPA
    public UsoApp() {}

    public UsoApp(int usuarioId, String app, LocalDate primerUso, LocalDate ultimoUso) {
        this.usuarioId = usuarioId;
        this.app = app;
        this.primerUso = primerUso;
        this.ultimoUso = ultimoUso;
    }

    public int getUsuarioId() { return usuarioId; }

    public String getApp() { return app; }

    public LocalDate getPrimerUso() { return primerUso; }

    public LocalDate getUltimoUso() { return ultimoUso; }

    public static class Clave implements Serializable {
        private int usuarioId;
        private String app;

        public Clave() {}

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Clave)) return false;
            Clave otra = (Clave) o;
            return usuarioId == otra.usuarioId && Objects.equals(app, otra.app);
        }

        @Override
        public int hashCode() {
            return Objects.hash(usuarioId, app);
        }
    }
}
