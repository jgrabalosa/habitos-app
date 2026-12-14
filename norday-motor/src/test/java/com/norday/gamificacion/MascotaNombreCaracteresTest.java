package com.norday.gamificacion;

import com.norday.gamificacion.service.MascotaService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Los caracteres del nombre se cuentan como se ven, no como unidades UTF-16. */
class MascotaNombreCaracteresTest {

    @Test
    void cuentaLetras() {
        assertEquals(4, MascotaService.caracteres("Nori"));
    }

    @Test
    void unaBanderaCuentaUno() {
        assertEquals(1, MascotaService.caracteres("🇪🇸")); // 🇪🇸
    }

    @Test
    void unEmojiCompuestoCuentaUno() {
        assertEquals(1, MascotaService.caracteres("👩‍💻")); // 👩‍💻
    }
}
