package com.norday.conocimiento.model;

import com.norday.core.model.Usuario;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * El aviso diario de los retos de un usuario (tabla aviso_conocimiento, V52).
 * Quien no lo ha tocado no tiene fila: vale lo de salida (activo, a las 20:00).
 */
@Entity
@Table(name = "aviso_conocimiento")
public class AvisoConocimiento {

    /** El id del usuario: como mucho una fila por cuenta. */
    @Id
    @Column(name = "usuario_id")
    private int usuarioId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "usuario_id", foreignKey = @ForeignKey(name = "FK_aviso_conocimiento_usuario"))
    private Usuario usuario;

    @ColumnDefault("true")
    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    /** La hora local del usuario. */
    @ColumnDefault("'20:00'")
    @Column(name = "hora", nullable = false)
    private LocalTime hora = ParametrosConocimiento.HORA_AVISO;

    /** El día (en su zona) del último aviso; null si ninguno. */
    @Column(name = "ultimo_aviso")
    private LocalDate ultimoAviso;

    // Constructor vacío — obligatorio para JPA
    public AvisoConocimiento() {}

    public AvisoConocimiento(Usuario usuario) {
        this.usuario = usuario;
    }

    public int getUsuarioId() { return usuarioId; }

    public Usuario getUsuario() { return usuario; }

    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    public LocalTime getHora() { return hora; }
    public void setHora(LocalTime hora) { this.hora = hora; }

    public LocalDate getUltimoAviso() { return ultimoAviso; }
    public void setUltimoAviso(LocalDate ultimoAviso) { this.ultimoAviso = ultimoAviso; }
}
