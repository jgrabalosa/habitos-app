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
        // Seis ofertas de temporada: las cuatro prendas y las dos comidas. Las luces de
        // invierno se retiraron en T-111d.
        verify(ofertaDAO, times(6)).save(ofertas.capture());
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
    void noHayFondos_seSiembraNingunoYLosViejosSeRetiran() {
        Producto atardecer = new Producto("FONDO_ATARDECER", "Atardecer", "x", "Fondo", "EQUIPABLE", 1000, null);
        Producto lluvia = new Producto("FONDO_LLUVIA", "Lluvia", "x", "Fondo", "EQUIPABLE", 1000, null);
        when(reloj.ahora()).thenReturn(Instant.parse("2026-11-20T00:30:00Z"));
        when(logroDAO.findAll()).thenReturn(List.of());
        when(productoDAO.findAll()).thenReturn(List.of(atardecer, lluvia));
        when(ofertaDAO.deProducto(anyInt())).thenReturn(List.of());
        inicializador.run();

        ArgumentCaptor<Producto> productos = ArgumentCaptor.forClass(Producto.class);
        verify(productoDAO, atLeastOnce()).save(productos.capture());
        assertTrue(productos.getAllValues().stream()
                .noneMatch(p -> p.getCodigo().startsWith("FONDO_")), "no hay fondos a la venta");
        assertFalse(atardecer.isActivo(), "ya no está en el catálogo: se retira");
        assertFalse(lluvia.isActivo(), "ya no está en el catálogo: se retira");
    }
}
