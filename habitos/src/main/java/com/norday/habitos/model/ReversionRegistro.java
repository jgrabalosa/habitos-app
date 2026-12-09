package com.norday.habitos.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Instantánea del estado previo a completar un hábito, para poder revertirlo
 * con exactitud. Los campos de la mascota son nullable a propósito: si el
 * usuario no tiene mascota, no hay nada que restaurar y null lo dice mejor que
 * un cero. La racha ya no se guarda: se retiró con sus cuatro columnas (T-150,
 * V48). La XP no es una instantánea sino lo que dio el completado, como las
 * monedas: al deshacer se resta, para no borrar la ganada después.
 */
@Entity
@Table(name = "reversion_registro")
public class ReversionRegistro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "reversion_id")
    private int reversionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registro_ref", nullable = false, foreignKey = @ForeignKey(name = "FK_reversion_registro"))
    private Registro registro;

    @Column(name = "mascota_experiencia_otorgada")
    private Integer mascotaExperienciaOtorgada;

    @Column(name = "mascota_dia_completo_previo")
    private LocalDate mascotaDiaCompletoPrevio;

    @Column(name = "monedas_otorgadas", nullable = false)
    private int monedasOtorgadas;

    @OneToMany(mappedBy = "reversion", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<ReversionLogro> logros = new ArrayList<>();

    // Constructor vacío — obligatorio para JPA
    public ReversionRegistro() {}

    // Constructor con parámetros
    public ReversionRegistro(Registro registro, Integer mascotaExperienciaOtorgada,
                              LocalDate mascotaDiaCompletoPrevio, int monedasOtorgadas) {
        this.registro = registro;
        this.mascotaExperienciaOtorgada = mascotaExperienciaOtorgada;
        this.mascotaDiaCompletoPrevio = mascotaDiaCompletoPrevio;
        this.monedasOtorgadas = monedasOtorgadas;
    }

    public int getReversionId() { return reversionId; }
    public void setReversionId(int reversionId) { this.reversionId = reversionId; }

    public Registro getRegistro() { return registro; }
    public void setRegistro(Registro registro) { this.registro = registro; }

    public Integer getMascotaExperienciaOtorgada() { return mascotaExperienciaOtorgada; }
    public void setMascotaExperienciaOtorgada(Integer mascotaExperienciaOtorgada) { this.mascotaExperienciaOtorgada = mascotaExperienciaOtorgada; }

    public LocalDate getMascotaDiaCompletoPrevio() { return mascotaDiaCompletoPrevio; }
    public void setMascotaDiaCompletoPrevio(LocalDate mascotaDiaCompletoPrevio) { this.mascotaDiaCompletoPrevio = mascotaDiaCompletoPrevio; }

    public int getMonedasOtorgadas() { return monedasOtorgadas; }
    public void setMonedasOtorgadas(int monedasOtorgadas) { this.monedasOtorgadas = monedasOtorgadas; }

    public List<ReversionLogro> getLogros() { return logros; }
    public void setLogros(List<ReversionLogro> logros) { this.logros = logros; }

    @Override
    public String toString() {
        return "ReversionRegistro{reversionId=" + reversionId + ", monedasOtorgadas=" + monedasOtorgadas + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ReversionRegistro that = (ReversionRegistro) o;
        return reversionId == that.reversionId;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(reversionId);
    }
}
