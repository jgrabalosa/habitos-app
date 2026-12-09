package com.norday.habitos.model.dto;

import com.norday.habitos.model.Tendencia;
import com.norday.habitos.model.Unidad;

import java.time.LocalDate;
import java.util.List;

public class HabitoDetalleDTO {

    private int habitoId;
    private String nombre;
    private String descripcion;
    private String icono; // null si el hábito no tiene
    // Siempre 0: la racha se retiró (T-150). Siguen saliendo porque la APK
    // 1.0.0 las pinta en el detalle (habito_detalle_screen.dart, sin ellas
    // pondría «null»); desde la 1.1.0 ninguna app las lee.
    private int rachaActual;
    private int rachaMaxima;
    private int totalCompletados;
    private int meta;
    private String frecuencia;
    private int completadosMesActual;
    private Double porcentajeMesActual; // null si frecuencia no es DIARIO (por ahora)
    private String mesConsultado;
    private List<RegistroDiaDTO> heatmap;
    private List<RegistroResumenDTO> ultimosRegistros;
    private Double valoracionMedia; // media de valoraciones 1-5, null si no hay ninguna
    private String diasSemana;
    // El ritmo, que sustituye a la racha en la app.
    private int ritmoNivel;           // de 1 a 5
    private Tendencia ritmoTendencia; // respecto a hace siete días
    // El cambio de objetivo programado, si lo hay; null si no.
    private ObjetivoProgramadoDTO objetivoProgramado;
    // Hábitos en minutos. minutosObjetivo y totalMinutos son null en un
    // hábito de VECES. totalMinutos es la suma de los minutos de todos sus
    // registros de minutos, también los de más.
    private Unidad unidad;
    private Integer minutosObjetivo;
    private Integer totalMinutos;

    public int getHabitoId() { return habitoId; }
    public void setHabitoId(int habitoId) { this.habitoId = habitoId; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public String getIcono() { return icono; }
    public void setIcono(String icono) { this.icono = icono; }

    public int getRachaActual() { return rachaActual; }
    public void setRachaActual(int rachaActual) { this.rachaActual = rachaActual; }

    public int getRachaMaxima() { return rachaMaxima; }
    public void setRachaMaxima(int rachaMaxima) { this.rachaMaxima = rachaMaxima; }

    public int getTotalCompletados() { return totalCompletados; }
    public void setTotalCompletados(int totalCompletados) { this.totalCompletados = totalCompletados; }

    public int getMeta() { return meta; }
    public void setMeta(int meta) { this.meta = meta; }

    public String getFrecuencia() { return frecuencia; }
    public void setFrecuencia(String frecuencia) { this.frecuencia = frecuencia; }

    public int getCompletadosMesActual() { return completadosMesActual; }
    public void setCompletadosMesActual(int completadosMesActual) { this.completadosMesActual = completadosMesActual; }

    public Double getPorcentajeMesActual() { return porcentajeMesActual; }
    public void setPorcentajeMesActual(Double porcentajeMesActual) { this.porcentajeMesActual = porcentajeMesActual; }

    public String getMesConsultado() { return mesConsultado; }
    public void setMesConsultado(String mesConsultado) { this.mesConsultado = mesConsultado; }

    public List<RegistroDiaDTO> getHeatmap() { return heatmap; }
    public void setHeatmap(List<RegistroDiaDTO> heatmap) { this.heatmap = heatmap; }

    public List<RegistroResumenDTO> getUltimosRegistros() { return ultimosRegistros; }
    public void setUltimosRegistros(List<RegistroResumenDTO> ultimosRegistros) { this.ultimosRegistros = ultimosRegistros; }

    public Double getValoracionMedia() { return valoracionMedia; }
    public void setValoracionMedia(Double valoracionMedia) { this.valoracionMedia = valoracionMedia; }

    public String getDiasSemana() { return diasSemana; }
    public void setDiasSemana(String diasSemana) { this.diasSemana = diasSemana; }

    public int getRitmoNivel() { return ritmoNivel; }
    public void setRitmoNivel(int ritmoNivel) { this.ritmoNivel = ritmoNivel; }

    public Tendencia getRitmoTendencia() { return ritmoTendencia; }
    public void setRitmoTendencia(Tendencia ritmoTendencia) { this.ritmoTendencia = ritmoTendencia; }

    public ObjetivoProgramadoDTO getObjetivoProgramado() { return objetivoProgramado; }
    public void setObjetivoProgramado(ObjetivoProgramadoDTO objetivoProgramado) { this.objetivoProgramado = objetivoProgramado; }

    public Unidad getUnidad() { return unidad; }
    public void setUnidad(Unidad unidad) { this.unidad = unidad; }

    public Integer getMinutosObjetivo() { return minutosObjetivo; }
    public void setMinutosObjetivo(Integer minutosObjetivo) { this.minutosObjetivo = minutosObjetivo; }

    public Integer getTotalMinutos() { return totalMinutos; }
    public void setTotalMinutos(Integer totalMinutos) { this.totalMinutos = totalMinutos; }
}
