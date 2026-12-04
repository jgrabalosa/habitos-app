package com.norday.core;

import com.norday.core.repository.IUsoAppDAO;
import com.norday.core.service.UsoAppService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UsoAppServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);

    @Mock
    private IUsoAppDAO usoAppDAO;

    @InjectMocks
    private UsoAppService servicio;

    @Test
    void primeraPeticionDelDia_escribeUnaVez() {
        servicio.anotar(1, "enfoque", HOY);

        verify(usoAppDAO, times(1)).anotar(1, "enfoque", HOY);
    }

    @Test
    void segundaPeticionElMismoDia_noEscribe() {
        servicio.anotar(1, "enfoque", HOY);
        servicio.anotar(1, "enfoque", HOY);

        verify(usoAppDAO, times(1)).anotar(1, "enfoque", HOY);
    }

    @Test
    void alDiaSiguiente_escribeDeNuevo() {
        servicio.anotar(1, "enfoque", HOY);
        servicio.anotar(1, "enfoque", HOY.plusDays(1));

        verify(usoAppDAO).anotar(1, "enfoque", HOY);
        verify(usoAppDAO).anotar(1, "enfoque", HOY.plusDays(1));
    }

    @Test
    void cadaAppDelMismoUsuario_escribeUnaVez() {
        servicio.anotar(1, "enfoque", HOY);
        servicio.anotar(1, "habitos", HOY);
        servicio.anotar(2, "enfoque", HOY);

        verify(usoAppDAO, times(3)).anotar(anyInt(), anyString(), any(LocalDate.class));
    }

    @Test
    void appNula_noAnotaNada() {
        servicio.anotar(1, null, HOY);
        servicio.anotar(1, null);

        verify(usoAppDAO, never()).anotar(anyInt(), any(), any());
    }

    @Test
    void siLaBaseFalla_noLanza_yLaSiguientePeticionReintenta() {
        doThrow(new RuntimeException("BD caída")).doNothing()
                .when(usoAppDAO).anotar(eq(1), eq("enfoque"), any(LocalDate.class));

        assertDoesNotThrow(() -> servicio.anotar(1, "enfoque", HOY));
        assertDoesNotThrow(() -> servicio.anotar(1, "enfoque", HOY));

        verify(usoAppDAO, times(2)).anotar(1, "enfoque", HOY);
    }
}
