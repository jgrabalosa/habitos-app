package com.norday.enfoque;

import com.norday.core.exception.ConflictoException;
import com.norday.core.model.Usuario;
import com.norday.core.service.TextosService;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.enfoque.model.EstadoAporte;
import com.norday.enfoque.model.EstadoSesion;
import com.norday.enfoque.model.MotivosEnfoque;
import com.norday.enfoque.model.SesionEnfoque;
import com.norday.enfoque.model.dto.PeticionSesionDTO;
import com.norday.enfoque.model.dto.PeticionSesionDTO.DestinoDTO;
import com.norday.enfoque.repository.ISesionEnfoqueDAO;
import com.norday.enfoque.service.DestinoNoDisponibleException;
import com.norday.enfoque.service.EtiquetaEnfoqueService;
import com.norday.enfoque.service.RelojEnfoque;
import com.norday.enfoque.service.PremioEnfoqueService;
import com.norday.enfoque.service.PremioEnfoqueService.Premio;
import com.norday.enfoque.service.SesionEnfoqueService;
import com.norday.enfoque.service.SesionEnfoqueService.Resultado;
import com.norday.enfoque.service.SesionInvalidaException;
import com.norday.gamificacion.model.ProgresoDestino;
import com.norday.gamificacion.model.ResultadoAporte;
import com.norday.gamificacion.service.DestinoMinutos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Registrar una sesión: lo que se guarda (con ArgumentCaptor sobre el DAO),
 * cuándo se llama al destino y con qué, y las reglas de la petición.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SesionEnfoqueServiceTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    /** Viernes 9-oct-2026, 10:00 en Madrid. */
    private static final Instant AHORA = Instant.parse("2026-10-09T08:00:00Z");
    private static final UUID CLAVE = UUID.fromString("3f1c6a52-6a0e-4c43-9a59-0b4f3c7c2b11");

    @Mock private ISesionEnfoqueDAO sesionDAO;
    @Mock private com.norday.core.repository.IUsuarioDAO usuarioDAO;
    @Mock private DestinoMinutos destinoHabito;
    @Mock private ZonaUsuarioService zonaUsuarioService;
    @Mock private TextosService textosService;
    @Mock private RelojEnfoque reloj;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private PremioEnfoqueService premioService;
    /** Sin stubs, ninguna etiqueta vale: paraSesion devuelve null (las etiquetas, en EtiquetasEnfoqueTest). */
    @Mock private EtiquetaEnfoqueService etiquetaService;

    private SesionEnfoqueService servicio;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        servicio = new SesionEnfoqueService();
        ReflectionTestUtils.setField(servicio, "sesionDAO", sesionDAO);
        ReflectionTestUtils.setField(servicio, "usuarioDAO", usuarioDAO);
        ReflectionTestUtils.setField(servicio, "destinos", List.of(destinoHabito));
        ReflectionTestUtils.setField(servicio, "zonaUsuarioService", zonaUsuarioService);
        ReflectionTestUtils.setField(servicio, "textosService", textosService);
        ReflectionTestUtils.setField(servicio, "reloj", reloj);
        ReflectionTestUtils.setField(servicio, "transactionManager", transactionManager);
        ReflectionTestUtils.setField(servicio, "premioService", premioService);
        ReflectionTestUtils.setField(servicio, "etiquetaService", etiquetaService);
        when(premioService.pagar(any(), any())).thenReturn(Premio.NADA);
        usuario = new Usuario();
        usuario.setUsuarioId(7);
        when(usuarioDAO.bloquear(7)).thenReturn(true);
        when(zonaUsuarioService.zonaDe(usuario)).thenReturn(MADRID);
        when(reloj.ahora()).thenReturn(AHORA);
        when(textosService.texto(anyString(), eq(usuario), any(Object[].class)))
                .thenAnswer(i -> i.getArgument(0));
        when(destinoHabito.tipo()).thenReturn("habito");
        when(sesionDAO.insertarSiClaveLibre(any())).thenReturn(41);
        // findById y releer devuelven lo último que se insertó, con el aporte
        // que se apuntó: el DAO de mentira se comporta como la tabla.
        when(sesionDAO.findById(41)).thenAnswer(i -> insertada());
        when(sesionDAO.releer(41)).thenAnswer(i -> {
            SesionEnfoque s = insertada();
            ArgumentCaptor<EstadoAporte> estado = ArgumentCaptor.forClass(EstadoAporte.class);
            ArgumentCaptor<String> motivo = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<Integer> minutos = ArgumentCaptor.forClass(Integer.class);
            ArgumentCaptor<Integer> monedas = ArgumentCaptor.forClass(Integer.class);
            ArgumentCaptor<Integer> xp = ArgumentCaptor.forClass(Integer.class);
            ArgumentCaptor<String> logros = ArgumentCaptor.forClass(String.class);
            verify(sesionDAO, atLeastOnce()).guardarAporte(eq(41), estado.capture(), motivo.capture(),
                    minutos.capture(), monedas.capture(), xp.capture(), logros.capture());
            s.setAporteEstado(estado.getValue());
            s.setAporteMotivo(motivo.getValue());
            s.setMinutosAportados(minutos.getValue());
            s.setMonedasAportadas(monedas.getValue());
            s.setXpAportada(xp.getValue());
            s.setLogrosAportados(logros.getValue());
            return s;
        });
    }

    private SesionEnfoque insertada() {
        ArgumentCaptor<SesionEnfoque> captor = ArgumentCaptor.forClass(SesionEnfoque.class);
        verify(sesionDAO, atLeastOnce()).insertarSiClaveLibre(captor.capture());
        SesionEnfoque s = captor.getValue();
        s.setId(41);
        return s;
    }

    private SesionEnfoque guardadaEnElAlta() {
        ArgumentCaptor<SesionEnfoque> captor = ArgumentCaptor.forClass(SesionEnfoque.class);
        verify(sesionDAO).insertarSiClaveLibre(captor.capture());
        return captor.getValue();
    }

    private static PeticionSesionDTO peticion(String inicio, int duracionSeg, int objetivo, String estado,
                                              DestinoDTO destino) {
        return new PeticionSesionDTO(CLAVE.toString(), inicio, duracionSeg, objetivo, estado, destino);
    }

    /** 25 min completados que terminan a las 9:50 de Madrid. */
    private static PeticionSesionDTO peticion25(DestinoDTO destino) {
        return peticion("2026-10-09T07:25:00Z", 1500, 25, "COMPLETADA", destino);
    }

    private static ResultadoAporte aceptado() {
        return new ResultadoAporte(ResultadoAporte.Estado.ACEPTADO, null, 12, 2, 25, 30, false, List.of("X"));
    }

    // ── Paso 1: lo que se guarda ─────────────────────────────────

    @Test
    void sinDestino_guardaLaSesionSinDestino_yNoLlamaANadie() {
        Resultado resultado = servicio.registrar(usuario, peticion25(null));

        SesionEnfoque guardada = guardadaEnElAlta();
        assertEquals(usuario, guardada.getUsuario());
        assertEquals(CLAVE, guardada.getClave());
        assertEquals(LocalDateTime.of(2026, 10, 9, 7, 25), guardada.getInicioUtc());
        assertEquals(1500, guardada.getDuracionSeg());
        assertEquals(25, guardada.getDuracionObjetivoMin());
        assertEquals(EstadoSesion.COMPLETADA, guardada.getEstado());
        assertEquals(LocalDate.of(2026, 10, 9), guardada.getDia());
        assertNull(guardada.getDestinoTipo());
        assertNull(guardada.getDestinoRef());
        assertEquals(EstadoAporte.SIN_DESTINO, guardada.getAporteEstado());
        assertEquals(0, guardada.getMinutosAportados());
        assertEquals(LocalDateTime.ofInstant(AHORA, ZoneOffset.UTC), guardada.getCreadoEn());
        verify(destinoHabito, never()).aportar(any(), any(), anyInt(), any(), any(), any());
        verify(sesionDAO, never()).guardarAporte(anyInt(), any(), any(), anyInt(), anyInt(), anyInt(), any());
        assertTrue(resultado.nueva());
        assertEquals(EstadoAporte.SIN_DESTINO, resultado.aporte().estado());
    }

    // ── Paso 1: el premio de la sesión ───────────────────────────

    @Test
    void elAlta_pagaElPremio_conLaSesionGuardada_yLoDevuelve() {
        Premio premio = new Premio(30, 5, List.of("ENFOQUE_PRIMERA_SESION"), false);
        when(premioService.pagar(eq(usuario), any())).thenReturn(premio);

        Resultado resultado = servicio.registrar(usuario, peticion25(null));

        ArgumentCaptor<SesionEnfoque> pagada = ArgumentCaptor.forClass(SesionEnfoque.class);
        verify(premioService).pagar(eq(usuario), pagada.capture());
        assertEquals(41, pagada.getValue().getId(), "la sesión ya guardada, con su id");
        assertSame(premio, resultado.premio());
    }

    @Test
    void elPremio_sePagaDespuesDeBloquearAlUsuario_yDeGuardarLaSesion() {
        when(destinoHabito.aportar(any(), any(), anyInt(), any(), any(), any())).thenReturn(aceptado());
        servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));
        var orden = inOrder(usuarioDAO, sesionDAO, premioService, destinoHabito);
        orden.verify(usuarioDAO).bloquear(7);
        orden.verify(sesionDAO).insertarSiClaveLibre(any());
        orden.verify(premioService).pagar(eq(usuario), any());
        orden.verify(destinoHabito).aportar(any(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void unReintento_noVuelveAPagar_yDevuelveElPremioGuardado() {
        SesionEnfoque guardada = yaGuardada(EstadoAporte.ACEPTADO);
        guardada.setPremioMonedas(30);
        guardada.setPremioXp(5);
        guardada.setPremioLogros("ENFOQUE_PRIMERA_SESION,MASCOTA_CRIA");
        guardada.setPremioTope(true);
        when(sesionDAO.findByClave(CLAVE)).thenReturn(guardada);
        when(destinoHabito.progreso(any(), any(), any())).thenReturn(new ProgresoDestino(25, 30, false));

        Resultado resultado = servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));

        verify(premioService, never()).pagar(any(), any());
        assertEquals(new Premio(30, 5, List.of("ENFOQUE_PRIMERA_SESION", "MASCOTA_CRIA"), true), resultado.premio());
    }

    @Test
    void siElAltaFalla_noSePagaNada() {
        when(sesionDAO.haySolape(anyInt(), any(), any())).thenReturn(true);
        assertThrows(RuntimeException.class, () -> servicio.registrar(usuario, peticion25(null)));
        verify(premioService, never()).pagar(any(), any());
    }

    @Test
    void elDia_esElDeInicioEnLaZonaDelUsuario() {
        // 23:30 UTC del jueves son las 01:30 del viernes en Madrid.
        servicio.registrar(usuario, peticion("2026-10-08T23:30:00Z", 1500, 25, "COMPLETADA", null));
        assertEquals(LocalDate.of(2026, 10, 9), guardadaEnElAlta().getDia());
    }

    @Test
    void conDestino_guardaPendiente_aportaLosMinutosEnteros_yApuntaElResultado() {
        when(destinoHabito.aportar(any(), any(), anyInt(), any(), any(), any())).thenReturn(aceptado());

        // 1559 s son 25 minutos enteros, no 26.
        Resultado resultado = servicio.registrar(usuario,
                peticion("2026-10-09T07:20:00Z", 1559, 25, "COMPLETADA", new DestinoDTO("habito", 3L)));

        SesionEnfoque alta = guardadaEnElAlta();
        assertEquals("habito", alta.getDestinoTipo());
        assertEquals(3L, alta.getDestinoRef());
        verify(destinoHabito).aportar(7L, 3L, 25, CLAVE, LocalDate.of(2026, 10, 9), "ENFOQUE");
        verify(sesionDAO).guardarAporte(41, EstadoAporte.ACEPTADO, null, 25, 12, 2, "X");
        assertEquals(EstadoAporte.ACEPTADO, resultado.aporte().estado());
        assertEquals(25, resultado.aporte().minutos());
        assertEquals(12, resultado.aporte().monedas());
        assertEquals(2, resultado.aporte().xp());
        assertEquals(25, resultado.aporte().minutosDia());
        assertEquals(30, resultado.aporte().minutosObjetivo());
        assertEquals(List.of("X"), resultado.aporte().logros());
    }

    @Test
    void elAlta_quedaPendienteAntesDeAportar() {
        when(destinoHabito.aportar(any(), any(), anyInt(), any(), any(), any())).thenAnswer(i -> {
            assertEquals(EstadoAporte.PENDIENTE, guardadaEnElAlta().getAporteEstado(),
                    "la sesión ya está guardada, PENDIENTE, cuando se aporta");
            return aceptado();
        });
        servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));
        verify(destinoHabito).aportar(any(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void unRechazoDelDestino_seApuntaConSuMotivo_ySinMinutos() {
        when(destinoHabito.aportar(any(), any(), anyInt(), any(), any(), any()))
                .thenReturn(ResultadoAporte.rechazado("aporte.habito.pausado"));
        Resultado resultado = servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));
        verify(sesionDAO).guardarAporte(41, EstadoAporte.RECHAZADO, "aporte.habito.pausado", 0, 0, 0, null);
        assertEquals(EstadoAporte.RECHAZADO, resultado.aporte().estado());
        assertEquals("aporte.habito.pausado", resultado.aporte().motivo());
        assertEquals(0, resultado.aporte().minutos());
    }

    @Test
    void perdida_conDestino_noAporta_ySeGuardaRechazada() {
        Resultado resultado = servicio.registrar(usuario,
                peticion("2026-10-09T07:00:00Z", 900, 25, "PERDIDA", new DestinoDTO("habito", 3L)));
        SesionEnfoque alta = guardadaEnElAlta();
        assertEquals(EstadoAporte.RECHAZADO, alta.getAporteEstado());
        assertEquals(MotivosEnfoque.SESION_PERDIDA, alta.getAporteMotivo());
        assertEquals(0, alta.minutos());
        verify(destinoHabito, never()).aportar(any(), any(), anyInt(), any(), any(), any());
        assertEquals(EstadoAporte.RECHAZADO, resultado.aporte().estado());
    }

    @Test
    void unTipoQueNadieDeclara_seRechaza_sinLlamarAlDestino() {
        servicio.registrar(usuario, peticion25(new DestinoDTO("libro", 3L)));
        verify(destinoHabito, never()).aportar(any(), any(), anyInt(), any(), any(), any());
        verify(sesionDAO).guardarAporte(41, EstadoAporte.RECHAZADO, MotivosEnfoque.DESTINO_DESCONOCIDO, 0, 0, 0,
                null);
    }

    @Test
    void unFalloDelDestino_saleComoDestinoNoDisponible_yLaSesionQuedaPendiente() {
        IllegalArgumentException causa = new IllegalArgumentException("inesperado");
        when(destinoHabito.aportar(any(), any(), anyInt(), any(), any(), any())).thenThrow(causa);
        DestinoNoDisponibleException e = assertThrows(DestinoNoDisponibleException.class,
                () -> servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L))));
        assertSame(causa, e.getCause());
        assertEquals(EstadoAporte.PENDIENTE, guardadaEnElAlta().getAporteEstado());
        verify(sesionDAO, never()).guardarAporte(anyInt(), any(), any(), anyInt(), anyInt(), anyInt(), any());
    }

    // ── Reintentos ───────────────────────────────────────────────

    private SesionEnfoque yaGuardada(EstadoAporte aporte) {
        SesionEnfoque s = new SesionEnfoque();
        s.setId(41);
        s.setUsuario(usuario);
        s.setClave(CLAVE);
        s.setInicioUtc(LocalDateTime.of(2026, 10, 9, 7, 25));
        s.setDuracionSeg(1500);
        s.setDuracionObjetivoMin(25);
        s.setEstado(EstadoSesion.COMPLETADA);
        s.setDia(LocalDate.of(2026, 10, 9));
        s.setDestinoTipo("habito");
        s.setDestinoRef(3L);
        s.setAporteEstado(aporte);
        s.setMinutosAportados(aporte == EstadoAporte.ACEPTADO ? 25 : 0);
        s.setCreadoEn(LocalDateTime.of(2026, 10, 9, 7, 51));
        return s;
    }

    @Test
    void reintento_deUnaSesionCerrada_devuelveLoGuardado_yElProgresoDeAhora_sinTocarNada() {
        SesionEnfoque guardada = yaGuardada(EstadoAporte.ACEPTADO);
        guardada.setMonedasAportadas(12);
        guardada.setXpAportada(2);
        guardada.setLogrosAportados("PRIMEROS_PASOS,RACHA_3");
        when(sesionDAO.findByClave(CLAVE)).thenReturn(guardada);
        when(destinoHabito.progreso(7L, 3L, LocalDate.of(2026, 10, 9)))
                .thenReturn(new ProgresoDestino(30, 30, true));

        Resultado resultado = servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));

        assertFalse(resultado.nueva());
        assertSame(guardada, resultado.sesion());
        assertEquals(EstadoAporte.ACEPTADO, resultado.aporte().estado());
        assertEquals(25, resultado.aporte().minutos());
        assertEquals(12, resultado.aporte().monedas());
        assertEquals(2, resultado.aporte().xp());
        assertEquals(List.of("PRIMEROS_PASOS", "RACHA_3"), resultado.aporte().logros());
        assertEquals(30, resultado.aporte().minutosDia());
        assertEquals(30, resultado.aporte().minutosObjetivo());
        assertEquals(true, resultado.aporte().diaHecho());
        verify(sesionDAO, never()).insertarSiClaveLibre(any());
        verify(destinoHabito, never()).aportar(any(), any(), anyInt(), any(), any(), any());
        verify(sesionDAO, never()).guardarAporte(anyInt(), any(), any(), anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    void reintento_deUnRechazo_noLeeElProgreso() {
        SesionEnfoque guardada = yaGuardada(EstadoAporte.RECHAZADO);
        guardada.setAporteMotivo("aporte.habito.pausado");
        when(sesionDAO.findByClave(CLAVE)).thenReturn(guardada);
        Resultado resultado = servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));
        assertEquals(EstadoAporte.RECHAZADO, resultado.aporte().estado());
        assertNull(resultado.aporte().minutosDia());
        assertEquals(List.of(), resultado.aporte().logros());
        verify(destinoHabito, never()).progreso(any(), any(), any());
    }

    @Test
    void losLogros_seGuardanSeparadosPorComas_yLosQueNoCabenSeQuedanFuera() {
        assertNull(SesionEnfoque.textoDeLogros(List.of()));
        assertNull(SesionEnfoque.textoDeLogros(null));
        assertEquals("A,B", SesionEnfoque.textoDeLogros(List.of("A", "B")));
        String largo = "X".repeat(600);
        assertEquals(largo, SesionEnfoque.textoDeLogros(List.of(largo, largo)));
        SesionEnfoque s = new SesionEnfoque();
        s.setLogrosAportados("A,B");
        assertEquals(List.of("A", "B"), s.logros());
    }

    @Test
    void reintento_deUnaSesionPendiente_laCompleta() {
        SesionEnfoque guardada = yaGuardada(EstadoAporte.PENDIENTE);
        when(sesionDAO.findByClave(CLAVE)).thenReturn(guardada);
        SesionEnfoque completada = yaGuardada(EstadoAporte.REPETIDO);
        completada.setMinutosAportados(25);
        doReturn(completada).when(sesionDAO).releer(41);
        when(destinoHabito.aportar(any(), any(), anyInt(), any(), any(), any())).thenReturn(
                new ResultadoAporte(ResultadoAporte.Estado.REPETIDO, null, 0, 0, 25, 30, false, List.of()));

        Resultado resultado = servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L)));

        assertFalse(resultado.nueva());
        verify(sesionDAO, never()).insertarSiClaveLibre(any());
        verify(destinoHabito).aportar(7L, 3L, 25, CLAVE, LocalDate.of(2026, 10, 9), "ENFOQUE");
        verify(sesionDAO).guardarAporte(41, EstadoAporte.REPETIDO, null, 25, 0, 0, null);
        assertEquals(EstadoAporte.REPETIDO, resultado.aporte().estado());
    }

    @Test
    void reintento_conOtroCuerpo_es409() {
        when(sesionDAO.findByClave(CLAVE)).thenReturn(yaGuardada(EstadoAporte.ACEPTADO));
        assertThrows(ConflictoException.class, () -> servicio.registrar(usuario,
                peticion("2026-10-09T07:25:00Z", 1560, 25, "COMPLETADA", new DestinoDTO("habito", 3L))));
        assertThrows(ConflictoException.class, () -> servicio.registrar(usuario, peticion25(null)));
        assertThrows(ConflictoException.class, () -> servicio.registrar(usuario,
                peticion25(new DestinoDTO("habito", 4L))));
        verify(sesionDAO, never()).insertarSiClaveLibre(any());
        verify(destinoHabito, never()).aportar(any(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void siLaCuentaYaNoExisteAlBloquear_404SinGuardarNada() {
        when(usuarioDAO.bloquear(7)).thenReturn(false);
        assertThrows(com.norday.core.exception.RecursoNoEncontradoException.class,
                () -> servicio.registrar(usuario, peticion25(null)));
        verify(sesionDAO, never()).insertarSiClaveLibre(any());
    }

    @Test
    void laClaveDeOtraCuenta_es409() {
        SesionEnfoque ajena = yaGuardada(EstadoAporte.ACEPTADO);
        Usuario otro = new Usuario();
        otro.setUsuarioId(8);
        ajena.setUsuario(otro);
        when(sesionDAO.findByClave(CLAVE)).thenReturn(ajena);
        assertThrows(ConflictoException.class,
                () -> servicio.registrar(usuario, peticion25(new DestinoDTO("habito", 3L))));
    }

    @Test
    void elAltaBloqueaAlUsuario_antesDeBuscarLaClave() {
        servicio.registrar(usuario, peticion25(null));
        var orden = inOrder(usuarioDAO, sesionDAO);
        orden.verify(usuarioDAO).bloquear(7);
        orden.verify(sesionDAO).findByClave(CLAVE);
        orden.verify(sesionDAO).haySolape(eq(7), any(), any());
        orden.verify(sesionDAO).insertarSiClaveLibre(any());
    }

    @Test
    void solape_es409_yNoGuarda() {
        when(sesionDAO.haySolape(7, LocalDateTime.of(2026, 10, 9, 7, 25), LocalDateTime.of(2026, 10, 9, 7, 50)))
                .thenReturn(true);
        assertThrows(ConflictoException.class, () -> servicio.registrar(usuario, peticion25(null)));
        verify(sesionDAO, never()).insertarSiClaveLibre(any());
    }

    // ── Validaciones ─────────────────────────────────────────────

    private void invalida(PeticionSesionDTO peticion, String clave) {
        SesionInvalidaException e = assertThrows(SesionInvalidaException.class,
                () -> servicio.registrar(usuario, peticion));
        assertEquals(clave, e.getMessage());
        verify(sesionDAO, never()).insertarSiClaveLibre(any());
    }

    @Test
    void validaciones() {
        invalida(null, "enfoque.peticion.clave");
        invalida(new PeticionSesionDTO("1-1-1-1-1", "2026-10-09T07:25:00Z", 1500, 25, "COMPLETADA", null),
                "enfoque.peticion.clave");
        invalida(peticion("ayer", 1500, 25, "COMPLETADA", null), "enfoque.peticion.inicio");
        invalida(peticion("2026-10-09T07:25:00Z", 1500, 25, "ABANDONADA", null), "enfoque.peticion.estado");
        invalida(peticion("2026-10-09T07:25:00Z", 1500, 25, null, null), "enfoque.peticion.estado");
        for (int objetivo : new int[]{5, 9, 12, 121, 125}) {
            invalida(peticion("2026-10-09T07:25:00Z", 1500, objetivo, "COMPLETADA", null),
                    "enfoque.peticion.objetivo");
        }
        invalida(peticion("2026-10-09T07:25:00Z", -1, 25, "PERDIDA", null), "enfoque.peticion.duracion");
        invalida(peticion("2026-10-09T05:00:00Z", 7261, 120, "COMPLETADA", null),
                "enfoque.peticion.duracion.maxima");
        invalida(peticion("2026-10-09T07:25:00Z", 599, 25, "TERMINADA", null), "enfoque.peticion.duracion.minima");
        // Más que la duración elegida más un minuto: 25 min son 1500 s, y 1561 se pasan.
        invalida(peticion("2026-10-09T07:20:00Z", 1561, 25, "COMPLETADA", null), "enfoque.peticion.duracion.objetivo");
        invalida(peticion("2026-10-09T07:20:00Z", 1561, 25, "PERDIDA", null), "enfoque.peticion.duracion.objetivo");
        invalida(peticion("2026-10-09T07:25:00Z", 599, 25, "COMPLETADA", null), "enfoque.peticion.duracion.minima");
        invalida(peticion("2026-10-09T07:25:00Z", 1500, 25, "COMPLETADA", new DestinoDTO(" ", 3L)),
                "enfoque.peticion.destino");
        invalida(peticion("2026-10-09T07:25:00Z", 1500, 25, "COMPLETADA", new DestinoDTO("habito", null)),
                "enfoque.peticion.destino");
        invalida(peticion("2026-10-09T07:25:00Z", 1500, 25, "COMPLETADA", new DestinoDTO("habito", 0L)),
                "enfoque.peticion.destino");
        invalida(peticion("2026-10-09T07:25:00Z", 1500, 25, "COMPLETADA",
                new DestinoDTO("x".repeat(21), 3L)), "enfoque.peticion.destino");
        // Termina 2 min y 1 s después de ahora.
        invalida(peticion("2026-10-09T07:37:01Z", 1500, 25, "COMPLETADA", null), "enfoque.peticion.futura");
        // Empezó hace 7 días y 1 s.
        invalida(peticion("2026-10-02T07:59:59Z", 1500, 25, "COMPLETADA", null), "enfoque.peticion.antigua");
    }

    @Test
    void losBordesQueSiValen() {
        servicio.registrar(usuario, peticion("2026-10-09T07:37:00Z", 1500, 25, "COMPLETADA", null));
        servicio.registrar(usuario, peticion("2026-10-02T08:00:00Z", 600, 10, "TERMINADA", null));
        servicio.registrar(usuario, peticion("2026-10-09T05:00:00Z", 7260, 120, "COMPLETADA", null));
        servicio.registrar(usuario, peticion("2026-10-09T07:00:00Z", 0, 25, "PERDIDA", null));
        servicio.registrar(usuario, peticion("2026-10-09T07:30:00Z", 1560, 25, "COMPLETADA", null));
        verify(sesionDAO, times(5)).insertarSiClaveLibre(any());
    }

    @Test
    void losMinutos_sonLosEnterosTranscurridos_ySoloSiCuenta() {
        SesionEnfoque s = new SesionEnfoque();
        s.setDuracionSeg(1499);
        s.setEstado(EstadoSesion.TERMINADA);
        assertEquals(24, s.minutos());
        s.setEstado(EstadoSesion.COMPLETADA);
        s.setDuracionSeg(1500);
        assertEquals(25, s.minutos());
        s.setEstado(EstadoSesion.PERDIDA);
        assertEquals(0, s.minutos());
    }

    // ── Resumen e historial ──────────────────────────────────────

    private SesionEnfoque sesionDel(LocalDate dia, int segundos, EstadoSesion estado) {
        SesionEnfoque s = new SesionEnfoque();
        s.setDia(dia);
        s.setDuracionSeg(segundos);
        s.setEstado(estado);
        return s;
    }

    @Test
    void resumen_cuentaSoloLasQueCuentan_conTodosLosDias() {
        LocalDate lunes = LocalDate.of(2026, 10, 5);
        when(sesionDAO.findByUsuarioEntre(7, lunes, lunes.plusDays(6))).thenReturn(List.of(
                sesionDel(lunes, 1500, EstadoSesion.COMPLETADA),
                sesionDel(lunes, 900, EstadoSesion.PERDIDA),
                sesionDel(lunes.plusDays(2), 610, EstadoSesion.TERMINADA)));
        var resumen = servicio.resumen(usuario, "2026-10-05", "2026-10-11");
        assertEquals(7, resumen.dias().size());
        assertEquals(25, resumen.dias().get(0).minutos());
        assertEquals(1, resumen.dias().get(0).sesiones());
        assertEquals(0, resumen.dias().get(1).minutos());
        assertEquals(10, resumen.dias().get(2).minutos());
        assertEquals(35, resumen.totalMinutos());
        assertEquals(2, resumen.totalSesiones());
    }

    @Test
    void resumen_rangoYFechas() {
        assertThrows(SesionInvalidaException.class, () -> servicio.resumen(usuario, "2026-10-11", "2026-10-05"));
        assertThrows(SesionInvalidaException.class, () -> servicio.resumen(usuario, "2026-08-08", "2026-10-09"));
        assertThrows(SesionInvalidaException.class, () -> servicio.resumen(usuario, null, "2026-10-09"));
        assertThrows(SesionInvalidaException.class, () -> servicio.resumen(usuario, "9-10-2026", "2026-10-09"));
        // 62 días justos valen.
        assertEquals(62, servicio.resumen(usuario, "2026-08-09", "2026-10-09").dias().size());
    }

    @Test
    void racha_diasSeguidosHastaHoyOAyer() {
        LocalDate hoy = LocalDate.of(2026, 10, 9);
        when(sesionDAO.diasQueCuentanHasta(7, hoy)).thenReturn(List.of(hoy, hoy.minusDays(1), hoy.minusDays(3)));
        assertEquals(2, servicio.resumen(usuario, "2026-10-09", "2026-10-09").rachaActual());

        when(sesionDAO.diasQueCuentanHasta(7, hoy)).thenReturn(List.of(hoy.minusDays(1), hoy.minusDays(2)));
        assertEquals(2, servicio.resumen(usuario, "2026-10-09", "2026-10-09").rachaActual(),
                "sin sesión hoy, la racha de ayer sigue viva");

        when(sesionDAO.diasQueCuentanHasta(7, hoy)).thenReturn(List.of(hoy.minusDays(2)));
        assertEquals(0, servicio.resumen(usuario, "2026-10-09", "2026-10-09").rachaActual());

        when(sesionDAO.diasQueCuentanHasta(7, hoy)).thenReturn(List.of());
        assertEquals(0, servicio.resumen(usuario, "2026-10-09", "2026-10-09").rachaActual());
    }

    @Test
    void historial_paginaYTamano() {
        when(sesionDAO.contar(7)).thenReturn(45L);
        var pagina = servicio.historial(usuario, 1, 20);
        verify(sesionDAO).pagina(7, 1, 20);
        assertTrue(pagina.hayMas());
        assertFalse(servicio.historial(usuario, 2, 20).hayMas());
        assertThrows(SesionInvalidaException.class, () -> servicio.historial(usuario, -1, 20));
        assertThrows(SesionInvalidaException.class, () -> servicio.historial(usuario, 0, 0));
        assertThrows(SesionInvalidaException.class, () -> servicio.historial(usuario, 0, 101));
        assertThrows(SesionInvalidaException.class, () -> servicio.historial(usuario, 10001, 20));
    }

    @Test
    void historial_laUltimaPaginaPermitida_yLasCuentasEnLong() {
        // 10000 páginas de 100: (10000 + 1) * 100 cabe en int, pero el total
        // de la tabla puede no caber: hayMas se calcula en long.
        when(sesionDAO.contar(7)).thenReturn(3_000_000_000L);
        var pagina = servicio.historial(usuario, 10000, 100);
        verify(sesionDAO).pagina(7, 10000, 100);
        assertTrue(pagina.hayMas());
    }
}
