package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.AvisoConocimiento;

public interface IAvisoConocimientoDAO {

    /** El aviso del usuario; null si no lo ha tocado (vale lo de salida). */
    AvisoConocimiento findByUsuario(int usuarioId);

    void save(AvisoConocimiento aviso);
    void update(AvisoConocimiento aviso);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);
}
