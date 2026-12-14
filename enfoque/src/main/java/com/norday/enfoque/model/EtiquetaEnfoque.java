package com.norday.enfoque.model;

import com.norday.core.model.Usuario;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDateTime;

/**
 * Una etiqueta propia de Norday Focus («Estudio», «Trabajo»…) para clasificar
 * sesiones sin Norday Habits (tabla etiqueta_enfoque, V49, T-216a).
 *
 * Una sesión lleva un hábito (su destino) o una etiqueta, nunca las dos.
 * Borrar una etiqueta es archivarla: sale de la lista, pero las sesiones la
 * conservan, con su nombre en el historial y la exportación. El nombre es
 * único por usuario entre las no archivadas, sin distinguir mayúsculas: lo
 * comprueba el servicio con el usuario bloqueado y lo garantiza en la base el
 * índice único parcial de la V49 (que la tabla que genera Hibernate en los
 * tests no tiene: lo prueba EtiquetasEnfoqueMigracionTest).
 *
 * {@code color} es un nombre de la paleta de la app (lavanda, menta…), no un
 * color: la app lo pinta con la identidad.
 */
@Entity
@Table(name = "etiqueta_enfoque",
        indexes = @Index(name = "idx_etiqueta_enfoque_usuario", columnList = "usuario_ref"))
public class EtiquetaEnfoque {

    public static final int LONGITUD_NOMBRE = 24;
    public static final int LONGITUD_COLOR = 12;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private int id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_ref", nullable = false,
            foreignKey = @ForeignKey(name = "FK_etiqueta_enfoque_usuario"))
    private Usuario usuario;

    @Column(name = "nombre", nullable = false, length = LONGITUD_NOMBRE)
    private String nombre;

    @Column(name = "color", nullable = false, length = LONGITUD_COLOR)
    private String color;

    @ColumnDefault("0")
    @Column(name = "orden", nullable = false)
    private int orden = 0;

    @ColumnDefault("false")
    @Column(name = "archivada", nullable = false)
    private boolean archivada = false;

    /** Sello de auditoría, en UTC. */
    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    public EtiquetaEnfoque() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }

    public boolean isArchivada() { return archivada; }
    public void setArchivada(boolean archivada) { this.archivada = archivada; }

    public LocalDateTime getCreadaEn() { return creadaEn; }
    public void setCreadaEn(LocalDateTime creadaEn) { this.creadaEn = creadaEn; }
}
