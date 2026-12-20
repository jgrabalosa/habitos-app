package com.norday.habitos.repository;

import com.norday.habitos.model.ReversionRegistro;

public interface IReversionRegistroDAO {

    void save(ReversionRegistro reversion);

    /** Puede devolver null: los registros anteriores a V9 no tienen instantánea. */
    ReversionRegistro findByRegistro(int registroId);

    /**
     * Las de esos registros, con sus logros, en una sola consulta (lo ganado
     * del detalle, D-126). Los registros sin reversión no salen.
     */
    java.util.List<ReversionRegistro> findByRegistros(java.util.Collection<Integer> registroIds);

    void delete(int reversionId);

    /** Borrado en bloque al eliminar la cuenta. Ver LimpiadorHabitos. */
    void deleteByHabito(int habitoId);
}
