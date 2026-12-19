package com.norday.core;

import com.norday.core.exception.PeticionInvalidaException;
import com.norday.core.model.RespuestaComoConocio;
import com.norday.core.repository.IRespuestaComoConocioDAO;
import com.norday.core.service.ComoNosConocisteService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * «¿Cómo nos conociste?» (D-132): una respuesta suelta, sin el usuario, con la
 * app de la cabecera y la fecha en UTC. Lo que no está en la lista no se guarda.
 */
@ExtendWith(MockitoExtension.class)
class ComoNosConocisteServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-19T22:30:00Z");

    @Mock
    private IRespuestaComoConocioDAO dao;

    @InjectMocks
    private ComoNosConocisteService servicio;

    @Test
    void unaOpcionDeLaLista_seGuardaConLaApp_yLaFechaEnUtc() {
        servicio.registrar("INSTAGRAM", "enfoque", AHORA);

        ArgumentCaptor<RespuestaComoConocio> guardada = ArgumentCaptor.forClass(RespuestaComoConocio.class);
        verify(dao).guardar(guardada.capture());
        assertEquals("INSTAGRAM", guardada.getValue().getOpcion());
        assertEquals("enfoque", guardada.getValue().getApp());
        assertEquals(LocalDateTime.of(2026, 12, 19, 22, 30), guardada.getValue().getFecha());
    }

    @Test
    void saltar_tambienSeGuarda() {
        servicio.registrar("SALTADO", "habitos", AHORA);

        ArgumentCaptor<RespuestaComoConocio> guardada = ArgumentCaptor.forClass(RespuestaComoConocio.class);
        verify(dao).guardar(guardada.capture());
        assertEquals("SALTADO", guardada.getValue().getOpcion());
    }

    @Test
    void sinCabecera_esHabits() {
        servicio.registrar("TIKTOK", null, AHORA);

        ArgumentCaptor<RespuestaComoConocio> guardada = ArgumentCaptor.forClass(RespuestaComoConocio.class);
        verify(dao).guardar(guardada.capture());
        assertEquals("habitos", guardada.getValue().getApp());
    }

    @Test
    void unaOpcionQueNoEstaEnLaLista_noSeGuarda() {
        assertThrows(PeticionInvalidaException.class, () -> servicio.registrar("FACEBOOK", "habitos", AHORA));
        assertThrows(PeticionInvalidaException.class, () -> servicio.registrar("instagram", "habitos", AHORA));
        assertThrows(PeticionInvalidaException.class, () -> servicio.registrar(null, "habitos", AHORA));
        verify(dao, never()).guardar(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unaAppDesconocida_noSeGuarda() {
        assertThrows(PeticionInvalidaException.class, () -> servicio.registrar("INSTAGRAM", "otra", AHORA));
        verify(dao, never()).guardar(org.mockito.ArgumentMatchers.any());
    }
}
