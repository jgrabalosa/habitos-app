package com.norday.core.repository;

import com.norday.core.model.CodigoRecuperacion;
import java.time.LocalDateTime;

public interface ICodigoRecuperacionDAO {

    void save(CodigoRecuperacion codigo);

    /** El código sin usar y sin caducar de ese email, o null. Como mucho hay uno. */
    CodigoRecuperacion findVigenteByEmail(String email);

    /**
     * Apunta un intento más de ese código. False si ya llevaba {@code maximo}:
     * no se comprueba. En un solo UPDATE, para que muchos intentos a la vez no
     * se cuelen antes de contar.
     */
    boolean gastarIntento(int codigoId, int maximo);

    /** Cuántos códigos de ese email caducan después de {@code cuando}, usados o no. */
    long contarQueCaducanDespuesDe(String email, LocalDateTime cuando);

    void update(CodigoRecuperacion codigo);
    void invalidarCodigosDeEmail(String email);

    /**
     * Borrado físico de todos los códigos de un email. Se usa al eliminar la
     * cuenta: invalidarlos no basta, la fila guarda el email en claro.
     */
    void deleteByEmail(String email);
}