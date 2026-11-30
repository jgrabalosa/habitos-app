package com.norday.conocimiento.model;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import java.time.LocalDateTime;

/**
 * Unidad de microlearning. La vista previa (antes del match) muestra solo
 * `previewCorto` y la portada; el `contenidoCompleto` se destapa después.
 *
 * Desde V38 la píldora viene del repo de contenido: `codigo` es la clave del
 * importador, `previewCorto` es el gancho, las tarjetas viven en
 * `pildora_tarjeta` y `contenidoCompleto` las guarda unidas (biblioteca y
 * compartir). `libroOrigen` queda obsoleto: el importador lo rellena con
 * «Autor, Título» por compatibilidad. Las fuentes (libros y autores, varias)
 * viven en {@link PildoraFuente} y {@link PildoraAutor}. Los defaults son los
 * de la migración.
 */
@Entity
@Table(name = "pildora",
        uniqueConstraints = @UniqueConstraint(name = "UK_pildora_codigo", columnNames = {"codigo"}),
        indexes = @Index(name = "idx_pildora_temario", columnList = "temario_id, orden_temario"))
public class Pildora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "pildora_id")
    private int pildoraId;

    @Column(name = "titulo", nullable = false, length = 200)
    private String titulo;

    /** Cita o resumen muy breve para la vista previa, antes del match. */
    @Column(name = "preview_corto", nullable = false, length = 300)
    private String previewCorto;

    /**
     * Contenido completo en Markdown. Puede llevar imágenes embebidas con la
     * sintaxis `![alt](url)`, así que no tiene tope de longitud útil.
     */
    @Column(name = "contenido_completo", nullable = false, columnDefinition = "TEXT")
    private String contenidoCompleto;

    /** Referencia de texto libre al libro origen; no es una relación a una entidad. */
    @Column(name = "libro_origen", length = 200)
    private String libroOrigen;

    /** Portada del libro (Google Books) para la vista previa. */
    @Column(name = "imagen_url", length = 500)
    private String imagenUrl;

    @Column(name = "activa", nullable = false)
    private boolean activa = true;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    /**
     * Clave estable del repo de contenido. Admite null solo porque la columna
     * se añadió a una tabla que ya existía (V38); toda píldora importada lo trae.
     */
    @Column(name = "codigo", length = 100)
    private String codigo;

    /** Null si es suelta: solo sale en el match, no en un temario. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "temario_id", foreignKey = @ForeignKey(name = "FK_pildora_temario"))
    private Temario temario;

    /** Su posición en el temario; null si es suelta. */
    @Column(name = "orden_temario")
    private Integer ordenTemario;

    @ColumnDefault("1")
    @Column(name = "nivel", nullable = false)
    private int nivel = 1;

    /**
     * Sube con cada cambio de texto en el repo. No es un {@code @Version} de
     * JPA: no controla escrituras concurrentes, solo dice qué texto hay.
     */
    @ColumnDefault("1")
    @Column(name = "version", nullable = false)
    private int version = 1;

    /** La licencia del texto (texto-propio, cc-by, cc0, dominio-publico). */
    @Column(name = "licencia", length = 30)
    private String licencia;

    // --- Categorías (guardadas en la base de datos, 28-nov). Los valores
    // cerrados los comprueba validar.py en el repo de contenido; aquí van como
    // texto para que un valor nuevo de la taxonomía no pida una migración.

    /** De concepto (una tesis con 2-4 ideas) o de hilo (un tramo del hilo de un autor). */
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'CONCEPTO'")
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoPildora tipo = TipoPildora.CONCEPTO;

    /**
     * Solo en las de hilo: de qué libro y capítulo sale (p. ej. warburton-c08).
     * Las de un mismo hilo van seguidas en su temario, por {@code ordenTemario}.
     */
    @Column(name = "hilo", length = 100)
    private String hilo;

    /** historia · mito-refutacion · pregunta-respuesta · autores-chocan · experimento-mental. */
    @Column(name = "estructura", length = 30)
    private String estructura;

    /** ninguno · linea-tiempo · comparacion · causa-efecto · proceso · espectro · esquema · grafico. */
    @Column(name = "visual", length = 30)
    private String visual;

    /** Si la tarjeta final lleva «cómo aplicarlo hoy». */
    @ColumnDefault("false")
    @Column(name = "aplicar_hoy", nullable = false)
    private boolean aplicarHoy;

    /** Si la píldora refuta un mito popular; el mito, en {@link #mito}. */
    @ColumnDefault("false")
    @Column(name = "refuta_mito", nullable = false)
    private boolean refutaMito;

    @Column(name = "mito", length = 300)
    private String mito;

    /** Minutos de lectura estimados. */
    @Column(name = "minutos")
    private Integer minutos;

    /** Quién la escribió: claude-chat · api. */
    @Column(name = "hecho_por", length = 30)
    private String hechoPor;

    /** Lo que dijo el juez: unanime · dividido. */
    @Column(name = "juicio", length = 30)
    private String juicio;

    /** ninguno · voz-quim · voz-ia. */
    @ColumnDefault("'ninguno'")
    @Column(name = "audio", nullable = false, length = 20)
    private String audio = "ninguno";

    /** El MP3, servido como fichero estático (no en la base de datos); null si no hay audio. */
    @Column(name = "audio_url", length = 500)
    private String audioUrl;

    @Column(name = "audio_segundos")
    private Integer audioSegundos;

    // Constructor vacío — obligatorio para JPA
    public Pildora() {}

    // Constructor con parámetros
    public Pildora(String titulo, String previewCorto, String contenidoCompleto, String libroOrigen,
                   String imagenUrl, boolean activa, LocalDateTime fechaCreacion) {
        this.titulo = titulo;
        this.previewCorto = previewCorto;
        this.contenidoCompleto = contenidoCompleto;
        this.libroOrigen = libroOrigen;
        this.imagenUrl = imagenUrl;
        this.activa = activa;
        this.fechaCreacion = fechaCreacion;
    }

    public int getPildoraId() { return pildoraId; }
    public void setPildoraId(int pildoraId) { this.pildoraId = pildoraId; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getPreviewCorto() { return previewCorto; }
    public void setPreviewCorto(String previewCorto) { this.previewCorto = previewCorto; }

    public String getContenidoCompleto() { return contenidoCompleto; }
    public void setContenidoCompleto(String contenidoCompleto) { this.contenidoCompleto = contenidoCompleto; }

    public String getLibroOrigen() { return libroOrigen; }
    public void setLibroOrigen(String libroOrigen) { this.libroOrigen = libroOrigen; }

    public String getImagenUrl() { return imagenUrl; }
    public void setImagenUrl(String imagenUrl) { this.imagenUrl = imagenUrl; }

    public boolean isActiva() { return activa; }
    public void setActiva(boolean activa) { this.activa = activa; }

    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(LocalDateTime fechaCreacion) { this.fechaCreacion = fechaCreacion; }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public Temario getTemario() { return temario; }
    public void setTemario(Temario temario) { this.temario = temario; }

    public Integer getOrdenTemario() { return ordenTemario; }
    public void setOrdenTemario(Integer ordenTemario) { this.ordenTemario = ordenTemario; }

    public int getNivel() { return nivel; }
    public void setNivel(int nivel) { this.nivel = nivel; }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public String getLicencia() { return licencia; }
    public void setLicencia(String licencia) { this.licencia = licencia; }

    public TipoPildora getTipo() { return tipo; }
    public void setTipo(TipoPildora tipo) { this.tipo = tipo; }

    public String getHilo() { return hilo; }
    public void setHilo(String hilo) { this.hilo = hilo; }

    public String getEstructura() { return estructura; }
    public void setEstructura(String estructura) { this.estructura = estructura; }

    public String getVisual() { return visual; }
    public void setVisual(String visual) { this.visual = visual; }

    public boolean isAplicarHoy() { return aplicarHoy; }
    public void setAplicarHoy(boolean aplicarHoy) { this.aplicarHoy = aplicarHoy; }

    public boolean isRefutaMito() { return refutaMito; }
    public void setRefutaMito(boolean refutaMito) { this.refutaMito = refutaMito; }

    public String getMito() { return mito; }
    public void setMito(String mito) { this.mito = mito; }

    public Integer getMinutos() { return minutos; }
    public void setMinutos(Integer minutos) { this.minutos = minutos; }

    public String getHechoPor() { return hechoPor; }
    public void setHechoPor(String hechoPor) { this.hechoPor = hechoPor; }

    public String getJuicio() { return juicio; }
    public void setJuicio(String juicio) { this.juicio = juicio; }

    public String getAudio() { return audio; }
    public void setAudio(String audio) { this.audio = audio; }

    public String getAudioUrl() { return audioUrl; }
    public void setAudioUrl(String audioUrl) { this.audioUrl = audioUrl; }

    public Integer getAudioSegundos() { return audioSegundos; }
    public void setAudioSegundos(Integer audioSegundos) { this.audioSegundos = audioSegundos; }

    @Override
    public String toString() {
        return "Pildora{pildoraId=" + pildoraId + ", titulo='" + titulo + "', activa=" + activa + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Pildora pildora = (Pildora) o;
        return pildoraId == pildora.pildoraId;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(pildoraId);
    }
}
