package com.norday.conocimiento.service;

import com.norday.conocimiento.model.ParametrosConocimiento;
import org.springframework.stereotype.Component;

/**
 * Si los retos cuentan: el pegado a la píldora, la bandeja, el freno y sus
 * logros. Lo dice {@link ParametrosConocimiento#RETOS_ACTIVOS}; va en un bean
 * para que los tests de los retos lo enciendan ({@code @MockitoSpyBean}), como
 * el reloj.
 *
 * Quien enseñe o cuente un reto lo pregunta aquí, nunca mira la constante.
 */
@Component
public class InterruptorRetos {

    public boolean activos() {
        return ParametrosConocimiento.RETOS_ACTIVOS;
    }
}
