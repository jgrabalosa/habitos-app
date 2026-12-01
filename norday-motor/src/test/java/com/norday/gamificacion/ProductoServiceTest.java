package com.norday.gamificacion;

import com.norday.core.exception.ConflictoException;
import com.norday.core.model.Usuario;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
import com.norday.gamificacion.repository.IProductoDAO;
import com.norday.gamificacion.repository.IUsuarioProductoDAO;
import com.norday.gamificacion.service.LogroService;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.ProductoService;
import com.norday.gamificacion.service.UsuarioMonedaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class ProductoServiceTest {

    @Mock
    private IProductoDAO productoDAO;

    @Mock
    private IUsuarioProductoDAO usuarioProductoDAO;

    @Mock
    private UsuarioMonedaService usuarioMonedaService;

    @Mock
    private MascotaService mascotaService;

    @Mock
    private LogroService logroService;

    @Mock
    private com.norday.core.repository.IUsuarioDAO usuarioDAO;

    // Las ofertas (T-022): sin ofertas, la compra es la de siempre.
    @Mock
    private com.norday.gamificacion.repository.IOfertaDAO ofertaDAO;

    @Mock
    private com.norday.gamificacion.service.RelojTienda reloj;

    @Mock
    private com.norday.core.service.ZonaUsuarioService zonaUsuarioService;

    // Lo puesto (T-023).
    @Mock
    private com.norday.gamificacion.repository.IUsuarioEquipadoDAO usuarioEquipadoDAO;

    // El recetario (T-108a): sin filas, la comida es la primera vez.
    @Mock
    private com.norday.gamificacion.repository.IComidaProbadaDAO comidaProbadaDAO;

    @InjectMocks
    private ProductoService productoService;

    private Usuario usuario;
    private Producto identidad;

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        usuario.setUsuarioId(1);
        // La fila del usuario existe al bloquearla.
        lenient().when(usuarioDAO.bloquear(1)).thenReturn(true);

        identidad = new Producto();
        identidad.setProductoId(10);
        identidad.setCodigo("TEMA_ALBA");
        identidad.setCategoria("Tema");
        identidad.setTipo("EQUIPABLE");
        identidad.setActivo(true);
        identidad.setNombre("Alba");
    }

    @Test
    void elegirIdentidad_laOtorgaYLaDejaEquipada() {
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);

        productoService.otorgarIdentidadElegida(usuario, 10);

        ArgumentCaptor<UsuarioProducto> captor = ArgumentCaptor.forClass(UsuarioProducto.class);
        verify(usuarioProductoDAO).save(captor.capture());
        UsuarioProducto guardado = captor.getValue();
        assertTrue(guardado.isEquipado());
        assertEquals(identidad, guardado.getProducto());
    }

    @Test
    void elegirIdentidad_siYaTieneUna_lanzaConflicto() {
        when(productoDAO.findById(10)).thenReturn(identidad);
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(true);

        assertThrows(ConflictoException.class,
                () -> productoService.otorgarIdentidadElegida(usuario, 10));

        verify(usuarioProductoDAO, never()).save(any());
    }

    @Test
    void elegirIdentidad_siNoEsCategoriaTema_lanzaConflicto() {
        Producto avatar = new Producto();
        avatar.setProductoId(20);
        avatar.setCategoria("Avatar");
        avatar.setActivo(true);
        when(productoDAO.findById(20)).thenReturn(avatar);

        assertThrows(ConflictoException.class,
                () -> productoService.otorgarIdentidadElegida(usuario, 20));

        verify(usuarioProductoDAO, never()).save(any());
    }

    @Test
    void elegirIdentidad_otorgaTambienElLogroDeEsaIdentidad() {
        // Es la decisión de regalar el primer tema con sus 250 puntos: si
        // alguien quita la llamada a otorgarLogroDeIdentidad, el usuario
        // nuevo se queda sin su primera victoria sin que ningún test se
        // entere.
        Producto profundidad = new Producto();
        profundidad.setProductoId(30);
        profundidad.setCodigo("TEMA_PROFUNDIDAD");
        profundidad.setCategoria("Tema");
        profundidad.setTipo("EQUIPABLE");
        profundidad.setActivo(true);
        profundidad.setNombre("Profundidad");

        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(30)).thenReturn(profundidad);

        productoService.otorgarIdentidadElegida(usuario, 30);

        verify(logroService).otorgarSiNoTiene(usuario, "IDENTIDAD_PROFUNDIDAD");
    }

    @Test
    void elegirIdentidad_regalaUnaComidaDeBienvenida() {
        Producto comida = new Producto();
        comida.setProductoId(40);
        comida.setCodigo("COMIDA_BASICA");
        comida.setCategoria("Consumible");
        comida.setTipo("CONSUMIBLE");
        comida.setActivo(true);

        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);
        when(productoDAO.findByCodigo("COMIDA_BASICA")).thenReturn(comida);

        productoService.otorgarIdentidadElegida(usuario, 10);

        ArgumentCaptor<UsuarioProducto> captor = ArgumentCaptor.forClass(UsuarioProducto.class);
        verify(usuarioProductoDAO, times(2)).save(captor.capture());
        UsuarioProducto regalada = captor.getAllValues().get(1);
        assertEquals(comida, regalada.getProducto());
        assertEquals(1, regalada.getCantidad());
        verify(usuarioMonedaService).registrarMovimiento(
                usuario, 0, "REGALO", 40, "Comida de bienvenida");
    }

    @Test
    void elegirIdentidad_sinComidaEnElCatalogo_laIdentidadSeOtorgaIgual() {
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);
        when(productoDAO.findByCodigo("COMIDA_BASICA")).thenReturn(null);

        assertDoesNotThrow(() -> productoService.otorgarIdentidadElegida(usuario, 10));

        verify(usuarioProductoDAO, times(1)).save(any());
    }

    /** La alfombra de la casa (T-068a), con su sitio Suelo y la versión 0.65.0. */
    private Producto alfombra() {
        Producto alfombra = new Producto();
        alfombra.setProductoId(50);
        alfombra.setCodigo("OBJETO_ALFOMBRA_REDONDA");
        alfombra.setNombre("Alfombra redonda");
        alfombra.setCategoria("Suelo");
        alfombra.setTipo("EQUIPABLE");
        alfombra.setActivo(true);
        alfombra.setVersionMinimaCore("0.65.0");
        return alfombra;
    }

    @Test
    void elegirIdentidadConCore065_regalaLaAlfombraEquipadaEnSuelo() {
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);
        // lenient: el servicio busca antes la comida, y el stub estricto de otro código
        // dispararía PotentialStubbingProblem.
        lenient().when(productoDAO.findByCodigo("OBJETO_ALFOMBRA_REDONDA")).thenReturn(alfombra());

        productoService.otorgarIdentidadElegida(usuario, 10, "0.65.0");

        ArgumentCaptor<UsuarioProducto> captor = ArgumentCaptor.forClass(UsuarioProducto.class);
        verify(usuarioProductoDAO, times(2)).save(captor.capture());
        UsuarioProducto regalada = captor.getAllValues().get(1);
        assertEquals("OBJETO_ALFOMBRA_REDONDA", regalada.getProducto().getCodigo());
        assertEquals(1, regalada.getCantidad());
        assertTrue(regalada.isEquipado());
        verify(usuarioEquipadoDAO).poner(eq(1), eq("Suelo"), anyInt());
        verify(usuarioMonedaService).registrarMovimiento(
                usuario, 0, "REGALO", 50, "Alfombra de bienvenida");
    }

    @Test
    void elegirIdentidadSinCabeceraOConCoreAnterior_noRegalaLaAlfombra() {
        lenient().when(productoDAO.findByCodigo("OBJETO_ALFOMBRA_REDONDA")).thenReturn(alfombra());
        lenient().when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        lenient().when(productoDAO.findById(10)).thenReturn(identidad);

        for (String core : new String[]{null, "0.63.0"}) {
            productoService.otorgarIdentidadElegida(usuario, 10, core);
        }

        verify(usuarioEquipadoDAO, never()).poner(anyInt(), eq("Suelo"), anyInt());
        verify(usuarioProductoDAO, times(2)).save(any()); // solo la identidad, dos veces
    }

    @Test
    void elegirIdentidadSinVersion_noRegalaLaAlfombra() {
        lenient().when(productoDAO.findByCodigo("OBJETO_ALFOMBRA_REDONDA")).thenReturn(alfombra());
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);

        productoService.otorgarIdentidadElegida(usuario, 10);

        verify(usuarioEquipadoDAO, never()).poner(anyInt(), eq("Suelo"), anyInt());
        verify(usuarioProductoDAO, times(1)).save(any());
    }

    @Test
    void elegirIdentidadConCore065_sinAlfombraEnElCatalogo_laIdentidadSeOtorgaIgual() {
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);
        lenient().when(productoDAO.findByCodigo("OBJETO_ALFOMBRA_REDONDA")).thenReturn(null);

        assertDoesNotThrow(() -> productoService.otorgarIdentidadElegida(usuario, 10, "0.65.0"));

        verify(usuarioProductoDAO, times(1)).save(any());
        verify(usuarioEquipadoDAO, never()).poner(anyInt(), eq("Suelo"), anyInt());
    }

    @Test
    void elegirIdentidadConCore065_siYaTieneLaAlfombra_noGuardaOtra() {
        Producto alfombra = alfombra();
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findById(10)).thenReturn(identidad);
        lenient().when(productoDAO.findByCodigo("OBJETO_ALFOMBRA_REDONDA")).thenReturn(alfombra);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 50))
                .thenReturn(new UsuarioProducto(usuario, alfombra, 1));

        productoService.otorgarIdentidadElegida(usuario, 10, "0.65.0");

        verify(usuarioProductoDAO, times(1)).save(any());
        verify(usuarioEquipadoDAO, never()).poner(anyInt(), eq("Suelo"), anyInt());
    }

    @Test
    void comprarProducto_siNoEsCategoriaTema_noOtorgaLogro() {
        Producto avatar = new Producto();
        avatar.setProductoId(20);
        avatar.setCodigo("AVATAR_ZORRO");
        avatar.setCategoria("Avatar");
        avatar.setTipo("EQUIPABLE");
        avatar.setPrecio(500);
        avatar.setActivo(true);

        when(productoDAO.findById(20)).thenReturn(avatar);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 20)).thenReturn(null);
        when(usuarioMonedaService.consultarSaldo(1)).thenReturn(1000);

        productoService.comprarProducto(usuario, 20);

        verifyNoInteractions(logroService);
    }

    @Test
    void comprarProducto_siEsUnTema_yaNoOtorgaLogro() {
        // El logro se mueve de comprar a equipar (ver
        // equiparProducto_siEsUnTema_otorgaElLogro): comprar ya no llama a
        // logroService y siempre devuelve lista vacía.
        Producto profundidad = new Producto();
        profundidad.setProductoId(30);
        profundidad.setCodigo("TEMA_PROFUNDIDAD");
        profundidad.setCategoria("Tema");
        profundidad.setTipo("EQUIPABLE");
        profundidad.setPrecio(500);
        profundidad.setActivo(true);
        profundidad.setNombre("Profundidad");

        when(productoDAO.findById(30)).thenReturn(profundidad);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 30)).thenReturn(null);
        when(usuarioMonedaService.consultarSaldo(1)).thenReturn(1000);

        List<String> logrosOtorgados = productoService.comprarProducto(usuario, 30);

        assertEquals(List.of(), logrosOtorgados);
        verifyNoInteractions(logroService);
    }

    @Test
    void equiparProducto_siEsUnTema_otorgaElLogro() {
        // El logro ahora se otorga aquí, no en comprarProducto.
        Producto profundidad = new Producto();
        profundidad.setProductoId(30);
        profundidad.setCodigo("TEMA_PROFUNDIDAD");
        profundidad.setCategoria("Tema");
        profundidad.setTipo("EQUIPABLE");
        profundidad.setActivo(true);
        profundidad.setNombre("Profundidad");

        UsuarioProducto poseido = new UsuarioProducto(usuario, profundidad, 1);

        when(usuarioProductoDAO.findByUsuarioYProducto(1, 30)).thenReturn(poseido);
        when(usuarioProductoDAO.findEquipadoPorCategoria(1, "Tema")).thenReturn(null);
        when(logroService.otorgarSiNoTiene(usuario, "IDENTIDAD_PROFUNDIDAD")).thenReturn(true);

        List<String> logrosOtorgados = productoService.equiparProducto(usuario, 30);

        assertEquals(List.of("IDENTIDAD_PROFUNDIDAD"), logrosOtorgados);
    }

    @Test
    void asegurarIdentidad_siYaTieneUna_noHaceNada() {
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(true);

        productoService.asegurarIdentidad(usuario);

        verify(usuarioProductoDAO, never()).save(any());
        verify(productoDAO, never()).findByCodigo(any());
    }

    @Test
    void asegurarIdentidad_siFaltaElTemaPorDefecto_noRevientaYNoOtorga() {
        when(usuarioProductoDAO.poseeAlgunoDeCategoria(1, "Tema")).thenReturn(false);
        when(productoDAO.findByCodigo("TEMA_PROFUNDIDAD")).thenReturn(null);

        assertDoesNotThrow(() -> productoService.asegurarIdentidad(usuario));

        verify(usuarioProductoDAO, never()).save(any());
    }

    private Producto consumible(int id, String codigo) {
        Producto producto = new Producto();
        producto.setProductoId(id);
        producto.setCodigo(codigo);
        producto.setCategoria("Protección");
        producto.setTipo("CONSUMIBLE");
        producto.setActivo(true);
        producto.setNombre(codigo);
        return producto;
    }

    @Test
    void gastarUnidad_restaUna() {
        Producto pausa = consumible(30, "PAUSA_X");
        UsuarioProducto poseido = new UsuarioProducto(usuario, pausa, 2);
        when(productoDAO.findByCodigo("PAUSA_X")).thenReturn(pausa);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 30)).thenReturn(poseido);

        productoService.gastarUnidad(usuario, "PAUSA_X");

        assertEquals(1, poseido.getCantidad());
        verify(usuarioProductoDAO).update(poseido);
    }

    @Test
    void gastarUnidad_sinUnidades_lanzaConflictoYNoToca() {
        Producto pausa = consumible(30, "PAUSA_X");
        UsuarioProducto poseido = new UsuarioProducto(usuario, pausa, 0);
        when(productoDAO.findByCodigo("PAUSA_X")).thenReturn(pausa);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 30)).thenReturn(poseido);

        assertThrows(ConflictoException.class,
                () -> productoService.gastarUnidad(usuario, "PAUSA_X"));
        verify(usuarioProductoDAO, never()).update(any());
    }

    @Test
    void gastarUnidad_siNoLoTiene_lanzaConflicto() {
        Producto pausa = consumible(30, "PAUSA_X");
        when(productoDAO.findByCodigo("PAUSA_X")).thenReturn(pausa);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 30)).thenReturn(null);

        assertThrows(ConflictoException.class,
                () -> productoService.gastarUnidad(usuario, "PAUSA_X"));
    }

    @Test
    void gastarUnidad_siElProductoNoExiste_lanzaConflicto() {
        when(productoDAO.findByCodigo("PAUSA_X")).thenReturn(null);

        assertThrows(ConflictoException.class,
                () -> productoService.gastarUnidad(usuario, "PAUSA_X"));
    }

    @Test
    void usarProducto_unConsumibleQueNoEsComida_seRechazaYNoGasta() {
        Producto pausa = consumible(30, "PAUSA_X");
        UsuarioProducto poseido = new UsuarioProducto(usuario, pausa, 2);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 30)).thenReturn(poseido);

        assertThrows(ConflictoException.class,
                () -> productoService.usarProducto(usuario, 30));
        assertEquals(2, poseido.getCantidad());
        verify(usuarioProductoDAO, never()).update(any());
    }

    @Test
    void usarProducto_conElTopeDeComidasDeHoy_esConflictoYNoGastaNiDaXp() {
        Producto comida = consumible(31, "COMIDA_BASICA");
        UsuarioProducto poseido = new UsuarioProducto(usuario, comida, 2);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 31)).thenReturn(poseido);
        when(mascotaService.comidasDeHoy(1)).thenReturn(MascotaService.COMIDAS_POR_DIA);

        assertThrows(ConflictoException.class, () -> productoService.usarProducto(usuario, 31));

        assertEquals(2, poseido.getCantidad());
        verify(usuarioProductoDAO, never()).update(any());
        verify(mascotaService, never()).ganarExperiencia(anyInt(), anyInt());
        verify(mascotaService, never()).registrarComida(anyInt());
    }

    @Test
    void usarProducto_porDebajoDelTope_gastaUnaUnidadYDaLaXp() {
        Producto comida = consumible(31, "COMIDA_BASICA");
        UsuarioProducto poseido = new UsuarioProducto(usuario, comida, 2);
        when(usuarioProductoDAO.findByUsuarioYProducto(1, 31)).thenReturn(poseido);
        when(mascotaService.comidasDeHoy(1)).thenReturn(MascotaService.COMIDAS_POR_DIA - 1);
        when(mascotaService.ganarExperiencia(1, 15)).thenReturn(
                new com.norday.gamificacion.model.dto.ResultadoExperienciaDTO(false, 1, null));

        productoService.usarProducto(usuario, 31);

        assertEquals(1, poseido.getCantidad());
        verify(mascotaService).ganarExperiencia(1, 15);
        verify(mascotaService).registrarComida(1);
    }
}
