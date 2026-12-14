package com.norday.gamificacion.repository;

import com.norday.gamificacion.model.ComidaProbada;
import java.util.List;

public interface IComidaProbadaDAO {
    void save(ComidaProbada comidaProbada);
    ComidaProbada find(int usuarioId, int productoId);
    List<ComidaProbada> findByUsuario(int usuarioId);
    void deleteByUsuario(int usuarioId);
}
