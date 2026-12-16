package com.norday.core.model;

import com.norday.core.model.Usuario;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

/**
 * Una categoría de Norday: las de serie (globales, con {@code codigo}) y las
 * propias de cada usuario. La comparten las apps (D-122, 16-dic-2026): lo que
 * clasifica cada una puede llevar la misma. El motor no sabe quién la usa: lo
 * avisa por
 * {@link com.norday.core.service.OyenteCategorias}.
 *
 * Borrar es archivar ({@link #archivada}): sale de las listas y no se puede
 * elegir, pero la fila se queda para lo que ya la llevaba.
 */
@Entity
@Table(name = "categoria")
public class Categoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "categoria_id")
    private int categoriaId;

    /**
     * Código estable del catálogo, para que el cliente pueda traducir la
     * categoría sin depender del texto que manda el servidor.
     *
     * Solo lo tienen las categorías globales. Las que crea el usuario van con
     * null: su nombre lo ha escrito él y no hay nada que traducir.
     */
    @Column(name = "codigo", unique = true, length = 50)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "descripcion", length = 200)
    private String descripcion;

    @Column(name = "color", length = 50)
    private String color;

    @Column(name = "icono", length = 50)
    private String icono;

    @Column(name = "es_global", nullable = false)
    private boolean esGlobal;

    @Column(name = "orden")
    private int orden;

    /**
     * Archivada: el usuario la borró. Ya no sale ni se elige; lo que la
     * llevaba decide, por {@link com.norday.core.service.OyenteCategorias},
     * si la suelta o la conserva. Las globales nunca se archivan.
     */
    @ColumnDefault("false")
    @Column(name = "archivada", nullable = false)
    private boolean archivada;

    @ManyToOne
    @JoinColumn(name = "creador_id", foreignKey = @ForeignKey(name = "FK_categoria_usuario"))
    private Usuario creador;

    // Constructor vacío — obligatorio para JPA
    public Categoria() {}

    // Constructor con parámetros
    public Categoria(String codigo, String nombre, String descripcion, String color, String icono, boolean esGlobal, int orden, Usuario creador) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.color = color;
        this.icono = icono;
        this.esGlobal = esGlobal;
        this.orden = orden;
        this.creador = creador;
    }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public int getCategoriaId() { return categoriaId; }
    public void setCategoriaId(int categoriaId) { this.categoriaId = categoriaId; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public String getIcono() { return icono; }
    public void setIcono(String icono) { this.icono = icono; }

    public boolean isEsGlobal() { return esGlobal; }
    public void setEsGlobal(boolean esGlobal) { this.esGlobal = esGlobal; }

    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }

    public boolean isArchivada() { return archivada; }
    public void setArchivada(boolean archivada) { this.archivada = archivada; }

    public Usuario getCreador() { return creador; }
    public void setCreador(Usuario creador) { this.creador = creador; }

    @Override
    public String toString() {
        return "Categoria{categoriaId=" + categoriaId + ", nombre='" + nombre + "', esGlobal=" + esGlobal + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Categoria categoria = (Categoria) o;
        return categoriaId == categoria.categoriaId;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(categoriaId);
    }
}