package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.core.service.ExportacionDatosService;
import com.norday.core.service.UsuarioService;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.UsuarioProducto;
import com.norday.gamificacion.repository.IProductoDAO;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.RelojTienda;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El recetario de Nori (T-108a) de punta a punta, con Postgres de verdad:
 * lo que se apunta al comer, los dos logros, GET /recetario, el borrado de
 * cuenta, la exportación y la V45.
 *
 * Como en ComidasDiaTest, el «día siguiente» sale de cambiar la zona del
 * usuario de Pago Pago a Kiritimati (25 horas de diferencia).
 */
@SpringBootTest
@AutoConfigureMockMvc
class RecetarioTest {

    private static final String AYER = "Pacific/Pago_Pago";
    private static final String HOY = "Pacific/Kiritimati";
    private static final List<String> COMIDAS = List.of("COMIDA_BASICA", "COMIDA_AGUA_FRESCA",
            "COMIDA_CHOCOLATE", "COMIDA_TURRON", "COMIDA_AGUA_GAS", "COMIDA_MIEL");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UsuarioService usuarioService;
    @Autowired private ExportacionDatosService exportacionDatosService;
    @Autowired private MascotaService mascotaService;
    @Autowired private IProductoDAO productoDAO;
    @Autowired private TransactionTemplate tx;

    /** Qué está a la venta depende del día (las comidas de temporada). */
    @MockitoSpyBean
    private RelojTienda reloj;

    @PersistenceContext
    private EntityManager em;

    private final List<Integer> usuarios = new ArrayList<>();
    private int usuarioId;

    @BeforeEach
    void usuarioConTodasLasComidas() {
        usuarioId = tx.execute(estado -> {
            Usuario u = new Usuario();
            u.setNombre("Test Recetario");
            u.setUsername("test-recetario-" + System.nanoTime());
            u.setEmail("test-recetario-" + System.nanoTime() + "@example.com");
            u.setContrasena("contrasenaDePrueba");
            u.setProveedorAuth("LOCAL");
            u.setFechaRegistro(LocalDateTime.now());
            u.setIdioma("es");
            u.setZonaHoraria(AYER);
            em.persist(u);
            for (String codigo : COMIDAS) {
                Producto p = productoDAO.findByCodigo(codigo);
                assertNotNull(p, "el catálogo siembra " + codigo);
                em.persist(new UsuarioProducto(u, p, 5));
            }
            return u.getUsuarioId();
        });
        usuarios.add(usuarioId);
        mascotaService.obtenerOCrear(usuarioId);
    }

    @AfterEach
    void borrar() {
        for (Integer id : usuarios) {
            usuarioService.eliminarCuenta(id);
        }
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(usuarioId, "recetario@example.com");
    }

    private int idDe(String codigo) {
        return productoDAO.findByCodigo(codigo).getProductoId();
    }

    private ResultActions comer(String codigo) throws Exception {
        return mockMvc.perform(post("/api/gamificacion/productos/usar/" + usuarioId + "/" + idDe(codigo))
                .header("Authorization", token()));
    }

    private ResultActions recetario(String versionCore) throws Exception {
        var peticion = get("/api/gamificacion/recetario/" + usuarioId).header("Authorization", token());
        if (versionCore != null) {
            peticion = peticion.header("X-Norday-Core", versionCore);
        }
        return mockMvc.perform(peticion);
    }

    private void cambiarDeZona(String zona) {
        tx.executeWithoutResult(estado -> em.find(Usuario.class, usuarioId).setZonaHoraria(zona));
    }

    private int filas() {
        return tx.execute(estado -> ((Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM comida_probada WHERE usuario_id = :u")
                .setParameter("u", usuarioId).getSingleResult()).intValue());
    }

    private Integer veces(String codigo) {
        int productoId = idDe(codigo);
        List<?> filas = tx.execute(estado -> em.createNativeQuery(
                        "SELECT veces FROM comida_probada WHERE usuario_id = :u AND producto_id = :p")
                .setParameter("u", usuarioId).setParameter("p", productoId)
                .getResultList());
        return filas.isEmpty() ? null : ((Number) filas.get(0)).intValue();
    }

    private boolean tieneLogro(String codigo) {
        return tx.execute(estado -> ((Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM usuario_logro ul JOIN logro l ON l.logro_id = ul.logro_id "
                        + "WHERE ul.usuario_id = :u AND l.codigo = :c")
                .setParameter("u", usuarioId).setParameter("c", codigo)
                .getSingleResult()).intValue() > 0);
    }

    @Test
    void laPrimeraVezEsTrueYLaSegundaFalse_yLaFilaCuenta() throws Exception {
        comer("COMIDA_BASICA").andExpect(status().isOk())
                .andExpect(jsonPath("$.primeraVez").value(true))
                .andExpect(jsonPath("$.xpGanada").value(15));
        assertEquals(1, veces("COMIDA_BASICA"));

        comer("COMIDA_BASICA").andExpect(status().isOk())
                .andExpect(jsonPath("$.primeraVez").value(false));
        assertEquals(2, veces("COMIDA_BASICA"));
        assertEquals(1, filas());
    }

    @Test
    void laCuartaDelDia_unaConflicto_noApuntaNada() throws Exception {
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_MIEL").andExpect(status().isConflict());

        assertNull(veces("COMIDA_MIEL"), "la cuarta no crea fila");
        assertEquals(3, veces("COMIDA_BASICA"));
        assertEquals(1, filas());
    }

    @Test
    void recetario3_alProbarLaTerceraDistinta_noAntes() throws Exception {
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_AGUA_FRESCA").andExpect(status().isOk());
        assertFalse(tieneLogro("RECETARIO_3"), "dos distintas no bastan");

        cambiarDeZona(HOY);
        comer("COMIDA_MIEL").andExpect(status().isOk());
        assertTrue(tieneLogro("RECETARIO_3"));
        assertFalse(tieneLogro("RECETARIO_COMPLETO"));
    }

    private void hoyUtc(String instante) {
        doReturn(Instant.parse(instante)).when(reloj).ahora();
    }

    @Test
    void recetarioCompleto_alProbarlasTodas() throws Exception {
        // En plena temporada: el turrón y el chocolate, a la venta.
        hoyUtc("2026-12-20T12:00:00Z");
        for (int i = 0; i < 3; i++) comer(COMIDAS.get(i)).andExpect(status().isOk());
        cambiarDeZona(HOY);
        for (int i = 3; i < 5; i++) comer(COMIDAS.get(i)).andExpect(status().isOk());
        assertFalse(tieneLogro("RECETARIO_COMPLETO"), "falta una");

        comer(COMIDAS.get(5)).andExpect(status().isOk());
        assertTrue(tieneLogro("RECETARIO_COMPLETO"));
        assertTrue(tieneLogro("RECETARIO_3"));
    }

    @Test
    void recetarioCompleto_fueraDeTemporada_noPideLasDeTemporada() throws Exception {
        // En marzo, el turrón (hasta el 7-ene) y el chocolate (hasta el 28-feb)
        // ya no se venden: no se pueden pedir para completarlo.
        hoyUtc("2027-03-15T12:00:00Z");
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_AGUA_FRESCA").andExpect(status().isOk());
        comer("COMIDA_AGUA_GAS").andExpect(status().isOk());
        assertFalse(tieneLogro("RECETARIO_COMPLETO"), "falta la miel");

        cambiarDeZona(HOY);
        comer("COMIDA_MIEL").andExpect(status().isOk());
        assertTrue(tieneLogro("RECETARIO_COMPLETO"));
    }

    @Test
    void getRecetario_daLoProbadoYLoNoProbado() throws Exception {
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_BASICA").andExpect(status().isOk());

        recetario("0.65.0").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_BASICA')].probada").value(true))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_BASICA')].veces").value(2))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_BASICA')].primeraVez").isNotEmpty())
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_BASICA')].aLaVenta").value(true))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_MIEL')].probada").value(false))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_MIEL')].veces").value(0))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_MIEL')].primeraVez").value((Object) null));
    }

    @Test
    void getRecetario_unaComidaQueElCoreNoAlcanza_noSale_salvoSiYaLaProbo() throws Exception {
        // Sin cabecera solo se ve lo que no pide versión mínima.
        recetario(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].codigo").value("COMIDA_BASICA"));

        comer("COMIDA_MIEL").andExpect(status().isOk());

        recetario(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_MIEL')].probada").value(true))
                .andExpect(jsonPath("$[?(@.codigo == 'COMIDA_MIEL')].aLaVenta").value(false));
    }

    @Test
    void borrarLaCuenta_borraSusFilas_yLaExportacionTraeElRecetario() throws Exception {
        comer("COMIDA_BASICA").andExpect(status().isOk());
        comer("COMIDA_MIEL").andExpect(status().isOk());

        @SuppressWarnings("unchecked")
        Map<String, Object> gamificacion = (Map<String, Object>) exportacionDatosService
                .exportar(usuarioId).get("gamificacion");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> recetario = (List<Map<String, Object>>) gamificacion.get("recetario");
        assertEquals(2, recetario.size());
        assertTrue(recetario.stream().anyMatch(c -> "COMIDA_MIEL".equals(c.get("codigo"))
                && Integer.valueOf(1).equals(c.get("veces")) && c.get("primeraVez") != null));

        usuarioService.eliminarCuenta(usuarioId);
        usuarios.remove(Integer.valueOf(usuarioId));
        assertEquals(0, filas());
    }

    /**
     * La V45, ejecutada tal cual está en el fichero en un esquema propio
     * (SET LOCAL, transacción que se deshace): las bayas quedan probadas para
     * la mascota con fecha_ultima_comida y no para la que no la tiene. Ver
     * ComidasDiaTest.laV35 para el porqué de no tocar las tablas reales.
     */
    @Test
    void laV45_marcaLasBayasAQuienHaAlimentadoAAlgunaVez() throws Exception {
        String sql = new ClassPathResource("db/migration/V45__comida_probada.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        List<String> sentencias = Arrays.stream(sql.replaceAll("(?m)^--.*$", "").split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        assertEquals(2, sentencias.size());

        List<?> filas = tx.execute(estado -> {
            em.createNativeQuery("CREATE SCHEMA prueba_v44").executeUpdate();
            em.createNativeQuery("SET LOCAL search_path TO prueba_v44").executeUpdate();
            em.createNativeQuery("CREATE TABLE prueba_v44.usuario (usuario_id INTEGER PRIMARY KEY)").executeUpdate();
            em.createNativeQuery("CREATE TABLE prueba_v44.producto (producto_id INTEGER PRIMARY KEY, codigo VARCHAR(50))").executeUpdate();
            em.createNativeQuery("CREATE TABLE prueba_v44.mascota (usuario_id INTEGER NOT NULL, fecha_ultima_comida DATE)").executeUpdate();
            em.createNativeQuery("INSERT INTO prueba_v44.usuario VALUES (1), (2)").executeUpdate();
            em.createNativeQuery("INSERT INTO prueba_v44.producto VALUES (10, 'COMIDA_BASICA'), (11, 'COMIDA_MIEL')").executeUpdate();
            em.createNativeQuery("INSERT INTO prueba_v44.mascota VALUES (1, DATE '2026-12-03'), (2, NULL)").executeUpdate();
            sentencias.forEach(s -> em.createNativeQuery(s).executeUpdate());
            List<?> resultado = em.createNativeQuery(
                    "SELECT usuario_id, producto_id, veces, "
                            + "primera_vez = TIMESTAMP WITH TIME ZONE '2026-12-03 00:00:00+00' "
                            + "FROM prueba_v44.comida_probada").getResultList();
            estado.setRollbackOnly();
            return resultado;
        });

        assertEquals(1, filas.size(), "solo la mascota con fecha_ultima_comida");
        Object[] fila = (Object[]) filas.get(0);
        assertEquals(1, ((Number) fila[0]).intValue());
        assertEquals(10, ((Number) fila[1]).intValue(), "las bayas");
        assertEquals(1, ((Number) fila[2]).intValue());
        assertEquals(Boolean.TRUE, fila[3], "primera_vez = el día, al principio, en UTC");
    }
}
