package com.norday.gamificacion.repository;

import com.norday.gamificacion.model.Logro;
import java.util.List;

public interface ILogroDAO {
    void save(Logro logro);
    Logro findById(int id);
    List<Logro> findAll();
    List<Logro> findActivos();
    List<Logro> findActivosParaApp(String appId);
    /** Activos compartidos (origenApp NULL) o de alguna de esas apps. */
    List<Logro> findActivosParaApps(java.util.Collection<String> apps);
    void update(Logro logro);
    void delete(int id);
    Logro findByCodigo(String codigo);
}