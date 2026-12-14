package com.norday.gamificacion.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

@Entity
@Table(name = "logro")
public class Logro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "logro_id")
    private int logroId;

    @Column(name = "codigo", nullable = false, unique = true, length = 50)
    private String codigo;

    @NotBlank(message = "El nombre es obligatorio")
    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "descripcion", nullable = false, length = 255)
    private String descripcion;

    @Column(name = "categoria", nullable = false, length = 50)
    private String categoria;

    @Column(name = "nivel", nullable = false, length = 20)
    private String nivel;

    @Column(name = "puntos", nullable = false)
    private int puntos;

    @Column(name = "icono", length = 100)
    private String icono;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    /**
     * De qué app del ecosistema es este logro. NULL significa compartido:
     * lo ven todas. Nullable a propósito — el catálogo que ya existe es de
     * todos y no hay que migrar ni una fila.
     */
    @Column(name = "origen_app", length = 30)
    private String origenApp;

    /**
     * De las series de medallas (bronce, plata, oro, diamante): a qué serie
     * pertenece, qué escalón es y qué medalla lleva. NULL en el logro suelto.
     * Nada lo llena todavía.
     */
    @Column(name = "serie", length = 30)
    private String serie;

    @Column(name = "escalon")
    private Integer escalon;

    @Column(name = "medalla", length = 10)
    private String medalla;

    // Constructor vacío — obligatorio para JPA
    public Logro() {}

    // Constructor con parámetros — logro compartido por todo el ecosistema
    public Logro(String codigo, String nombre, String descripcion, String categoria,
                 String nivel, int puntos, String icono) {
        this(codigo, nombre, descripcion, categoria, nivel, puntos, icono, null);
    }

    // Igual, pero exclusivo de una app
    public Logro(String codigo, String nombre, String descripcion, String categoria,
                 String nivel, int puntos, String icono, String origenApp) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.categoria = categoria;
        this.nivel = nivel;
        this.puntos = puntos;
        this.icono = icono;
        this.origenApp = origenApp;
        this.activo = true;
    }

    public int getLogroId() { return logroId; }
    public void setLogroId(int logroId) { this.logroId = logroId; }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }

    public String getNivel() { return nivel; }
    public void setNivel(String nivel) { this.nivel = nivel; }

    public int getPuntos() { return puntos; }
    public void setPuntos(int puntos) { this.puntos = puntos; }

    public String getIcono() { return icono; }
    public void setIcono(String icono) { this.icono = icono; }

    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    public String getOrigenApp() { return origenApp; }
    public void setOrigenApp(String origenApp) { this.origenApp = origenApp; }

    public String getSerie() { return serie; }
    public void setSerie(String serie) { this.serie = serie; }

    public Integer getEscalon() { return escalon; }
    public void setEscalon(Integer escalon) { this.escalon = escalon; }

    public String getMedalla() { return medalla; }
    public void setMedalla(String medalla) { this.medalla = medalla; }

    @Override
    public String toString() {
        return "Logro{logroId=" + logroId + ", codigo='" + codigo + "', nombre='" + nombre + "'}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Logro logro = (Logro) o;
        return logroId == logro.logroId;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(logroId);
    }
}