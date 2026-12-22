package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.AvisoConocimiento;

public interface IAvisoConocimientoDAO {

    /** El aviso del usuario; null si no lo ha tocado (vale lo de salida). */
    AvisoConocimiento findByUsuario(int usuarioId);

    /** Los avisos de esos usuarios por id; el que no tiene fila no sale. Con la colección vacía, mapa vacío sin consultar. */
    java.util.Map<Integer, AvisoConocimiento> findByUsuarios(java.util.Collection<Integer> ids);

    void save(AvisoConocimiento aviso);
    void update(AvisoConocimiento aviso);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorConocimiento. */
    void deleteByUsuario(int usuarioId);
}
