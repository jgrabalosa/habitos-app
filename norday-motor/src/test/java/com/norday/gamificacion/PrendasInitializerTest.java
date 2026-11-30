package com.norday.gamificacion;

import com.norday.gamificacion.config.CatalogoGamificacionInitializer;
import com.norday.gamificacion.model.Oferta;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.repository.IOfertaDAO;
import com.norday.gamificacion.repository.IProductoDAO;
import com.norday.gamificacion.service.RelojTienda;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * La fecha de inicio de las ofertas de las prendas (N-13), con el reloj
 * fijado: el día anterior al del alta en UTC y, si el alta llega después de
 * que acabe una temporada, una oferta de un día en su último día (nunca
 * desde > hasta, que el CHECK de la tabla rechazaría al arrancar).
 */
@ExtendWith(MockitoExtension.class)
class PrendasInitializerTest {

    @Mock private ILogroDAO logroDAO;
    @Mock private IProductoDAO productoDAO;
    @Mock private IOfertaDAO ofertaDAO;
    @Mock private RelojTienda reloj;
    @InjectMocks private CatalogoGamificacionInitializer inicializador;

    private Map<String, Oferta> arrancarEl(String instante) {
        when(reloj.ahora()).thenReturn(Instant.parse(instante));
        when(logroDAO.findAll()).thenReturn(List.of());
        when(productoDAO.findAll()).thenReturn(List.of());
        when(ofertaDAO.deProducto(anyInt())).thenReturn(List.of());
        inicializador.run();
        ArgumentCaptor<Oferta> ofertas = ArgumentCaptor.forClass(Oferta.class);
        // Siete ofertas de temporada: las cuatro prendas, las dos comidas y las luces (T-068a).
        verify(ofertaDAO, times(7)).save(ofertas.capture());
        return ofertas.getAllValues().stream()
                .collect(Collectors.toMap(o -> o.getProducto().getCodigo(), o -> o));
    }

    @Test
    void empiezanElDiaAnteriorAlDelAltaEnUTC() {
        Map<String, Oferta> ofertas = arrancarEl("2026-11-20T00:30:00Z");
        ofertas.values().forEach(o -> assertEquals(LocalDate.of(2026, 11, 19), o.getDesde(),
                o.getProducto().getCodigo()));
        assertEquals(0, ofertas.get("PRENDA_GORRO_NOEL").getPrecio());
        assertEquals(LocalDate.of(2027, 1, 7), ofertas.get("PRENDA_TRAJE_NOEL").getHasta());
        assertEquals(LocalDate.of(2027, 2, 28), ofertas.get("PRENDA_BUFANDA").getHasta());
        // Las dos comidas de temporada (T-078) salen por el mismo camino.
        assertEquals(LocalDate.of(2027, 2, 28), ofertas.get("COMIDA_CHOCOLATE").getHasta());
        assertEquals(150, ofertas.get("COMIDA_TURRON").getPrecio());
        // Las luces de invierno (T-068a) salen por el mismo camino.
        assertEquals(LocalDate.of(2027, 2, 28), ofertas.get("OBJETO_LUCES_INVIERNO").getHasta());
        assertEquals(400, ofertas.get("OBJETO_LUCES_INVIERNO").getPrecio());
    }

    @Test
    void unAltaDespuesDeLaTemporada_noDaDesdeMayorQueHasta() {
        Map<String, Oferta> ofertas = arrancarEl("2027-03-05T12:00:00Z");
        ofertas.values().forEach(o -> assertFalse(o.getDesde().isAfter(o.getHasta()),
                o.getProducto().getCodigo()));
        assertEquals(LocalDate.of(2027, 1, 7), ofertas.get("PRENDA_GORRO_NOEL").getDesde());
        assertEquals(LocalDate.of(2027, 2, 28), ofertas.get("PRENDA_GORRO_LANA").getDesde());
        assertEquals(LocalDate.of(2027, 2, 28), ofertas.get("COMIDA_CHOCOLATE").getDesde());
        assertEquals(LocalDate.of(2027, 1, 7), ofertas.get("COMIDA_TURRON").getDesde());
    }

    // Los dos fondos de la casa de Nori (T-067a).

    private List<Producto> productosGuardadosAlArrancar() {
        when(reloj.ahora()).thenReturn(Instant.parse("2026-11-20T00:30:00Z"));
        when(logroDAO.findAll()).thenReturn(List.of());
        when(productoDAO.findAll()).thenReturn(List.of());
        when(ofertaDAO.deProducto(anyInt())).thenReturn(List.of());
        inicializador.run();
        ArgumentCaptor<Producto> productos = ArgumentCaptor.forClass(Producto.class);
        verify(productoDAO, atLeastOnce()).save(productos.capture());
        return productos.getAllValues();
    }

    @Test
    void losDosFondos_seCreanConSusDatos_ySinOferta() {
        List<Producto> fondos = productosGuardadosAlArrancar().stream()
                .filter(p -> p.getCodigo().startsWith("FONDO_")).toList();
        assertEquals(List.of("FONDO_ATARDECER", "FONDO_LLUVIA"),
                fondos.stream().map(Producto::getCodigo).toList());
        fondos.forEach(p -> {
            assertEquals("Fondo", p.getCategoria(), p.getCodigo());
            assertEquals("EQUIPABLE", p.getTipo(), p.getCodigo());
            assertEquals(1000, p.getPrecio(), p.getCodigo());
            assertEquals("CASA", p.getColeccion(), p.getCodigo());
            assertEquals("0.65.0", p.getVersionMinimaCore(), p.getCodigo());
            assertNull(p.getOrigenApp(), p.getCodigo());
            assertFalse(p.getDescripcion().isBlank(), p.getCodigo());
        });
        // Solo las siete ofertas de temporada (las luces de invierno incluidas):
        // los fondos se venden siempre.
        verify(ofertaDAO, times(7)).save(any(Oferta.class));
    }

    @Test
    void losFondosQueYaExisten_noSeVuelvenACrearNiSeRetiran() {
        Producto atardecer = new Producto("FONDO_ATARDECER", "Atardecer", "x", "Fondo", "EQUIPABLE", 1000, null);
        when(reloj.ahora()).thenReturn(Instant.parse("2026-11-20T00:30:00Z"));
        when(logroDAO.findAll()).thenReturn(List.of());
        when(productoDAO.findAll()).thenReturn(List.of(atardecer));
        lenient().when(productoDAO.findByCodigo(anyString())).thenReturn(null);
        when(productoDAO.findByCodigo("FONDO_ATARDECER")).thenReturn(atardecer);
        when(ofertaDAO.deProducto(anyInt())).thenReturn(List.of());
        inicializador.run();

        ArgumentCaptor<Producto> productos = ArgumentCaptor.forClass(Producto.class);
        verify(productoDAO, atLeastOnce()).save(productos.capture());
        assertTrue(productos.getAllValues().stream()
                .noneMatch(p -> "FONDO_ATARDECER".equals(p.getCodigo())), "ya existía");
        assertTrue(atardecer.isActivo(), "está en el catálogo del motor: no se retira");
    }
}
