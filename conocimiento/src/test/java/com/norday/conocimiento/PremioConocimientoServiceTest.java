package com.norday.conocimiento;

import com.norday.conocimiento.model.ParametrosConocimiento;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** El recorte por el tope diario, sin base de datos. */
class PremioConocimientoServiceTest {

    private static int recortar(int quiere, int yaPagado, int tope) throws Exception {
        Method metodo = Class.forName("com.norday.conocimiento.service.PremioConocimientoService")
                .getDeclaredMethod("recortar", int.class, int.class, int.class);
        metodo.setAccessible(true);
        return (int) metodo.invoke(null, quiere, yaPagado, tope);
    }

    @Test
    void conHuecoPagaLoQueQuiere() throws Exception {
        assertEquals(5, recortar(5, 0, ParametrosConocimiento.TOPE_MONEDAS_DIA));
        assertEquals(5, recortar(5, 55, ParametrosConocimiento.TOPE_MONEDAS_DIA));
    }

    @Test
    void conHuecoAMediasPagaSoloElHueco() throws Exception {
        assertEquals(2, recortar(5, 58, ParametrosConocimiento.TOPE_MONEDAS_DIA));
        assertEquals(1, recortar(1, 11, ParametrosConocimiento.TOPE_XP_DIA));
    }

    @Test
    void sinHuecoNoPagaNada() throws Exception {
        assertEquals(0, recortar(5, ParametrosConocimiento.TOPE_MONEDAS_DIA, ParametrosConocimiento.TOPE_MONEDAS_DIA));
        assertEquals(0, recortar(1, ParametrosConocimiento.TOPE_XP_DIA, ParametrosConocimiento.TOPE_XP_DIA));
    }

    @Test
    void pasadoElTopeNuncaEsNegativo() throws Exception {
        assertEquals(0, recortar(5, 70, ParametrosConocimiento.TOPE_MONEDAS_DIA));
    }
}
