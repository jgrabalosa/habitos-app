package com.norday;

import com.norday.core.model.Usuario;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.habitos.model.Frecuencia;
import com.norday.habitos.model.Habito;
import com.norday.habitos.model.HabitoObjetivo;
import com.norday.habitos.model.Objetivo;
import com.norday.habitos.model.Registro;
import com.norday.habitos.model.ReversionLogro;
import com.norday.habitos.model.ReversionRegistro;
import com.norday.habitos.model.Ritmo;
import com.norday.habitos.model.dto.HabitoDetalleDTO;
import com.norday.habitos.model.dto.RegistroResumenDTO;
import com.norday.habitos.service.HabitoService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lo ganado en cada registro del detalle del hábito (D-126): las monedas, la
 * XP y los códigos de los logros que guardó su {@link ReversionRegistro}, con
 * la aplicación ensamblada y Postgres de verdad. Sin reversión (registros
 * anteriores a la V9), monedas y XP a null y sin logros.
 */
@SpringBootTest
@Transactional
class GanadoDetalleTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Autowired private HabitoService habitoService;
    @Autowired private ILogroDAO logroDAO;

    @PersistenceContext
    private EntityManager em;

    private Habito habito() {
        Usuario usuario = new Usuario();
        usuario.setNombre("Test Ganado");
        usuario.setUsername("test-ganado-" + System.nanoTime());
        usuario.setEmail("test-ganado-" + System.nanoTime() + "@example.com");
        usuario.setContrasena("contrasenaDePrueba");
        usuario.setProveedorAuth("LOCAL");
        usuario.setFechaRegistro(LocalDateTime.now());
        usuario.setIdioma("es");
        usuario.setZonaHoraria("Europe/Madrid");
        em.persist(usuario);
        LocalDate inicio = LocalDate.now(MADRID).minusDays(10);
        Objetivo objetivo = new Objetivo(Frecuencia.DIARIO, 1, null);
        Habito habito = new Habito("Leer", null, objetivo.frecuencia(), objetivo.meta(), usuario, null, inicio);
        em.persist(habito);
        em.persist(new HabitoObjetivo(habito, inicio, objetivo));
        em.persist(new Ritmo(habito, inicio));
        return habito;
    }

    private Registro registro(Habito habito, LocalDate fecha) {
        Registro registro = new Registro(habito, true, null, fecha);
        em.persist(registro);
        return registro;
    }

    private static RegistroResumenDTO de(HabitoDetalleDTO detalle, Registro registro) {
        return detalle.getUltimosRegistros().stream()
                .filter(r -> r.getRegistroId() == registro.getRegistroId())
                .findFirst().orElseThrow();
    }

    @Test
    void cadaRegistroTraeLoQueGanoSuPaso() {
        LocalDate hoy = LocalDate.now(MADRID);
        Habito habito = habito();
        Registro conLogro = registro(habito, hoy);
        Registro sinLogro = registro(habito, hoy.minusDays(1));
        Registro sinReversion = registro(habito, hoy.minusDays(2));

        Logro primerosPasos = logroDAO.findByCodigo("PRIMEROS_PASOS");
        assertNotNull(primerosPasos, "el inicializador siembra PRIMEROS_PASOS");
        ReversionRegistro r1 = new ReversionRegistro(conLogro, 10, null, 70);
        r1.getLogros().add(new ReversionLogro(r1, primerosPasos.getLogroId()));
        em.persist(r1);
        em.persist(new ReversionRegistro(sinLogro, 10, null, 20));
        em.flush();
        em.clear();

        HabitoDetalleDTO detalle = habitoService.obtenerDetalle(habito.getHabitoId(), YearMonth.from(hoy));

        RegistroResumenDTO a = de(detalle, conLogro);
        assertEquals(70, a.getMonedas(), "todo lo del paso, también las monedas del logro");
        assertEquals(10, a.getXp());
        assertEquals(List.of("PRIMEROS_PASOS"), a.getLogros());

        RegistroResumenDTO b = de(detalle, sinLogro);
        assertEquals(20, b.getMonedas());
        assertEquals(10, b.getXp());
        assertTrue(b.getLogros().isEmpty());

        RegistroResumenDTO c = de(detalle, sinReversion);
        assertNull(c.getMonedas(), "sin reversión no se sabe: null, no 0");
        assertNull(c.getXp());
        assertTrue(c.getLogros().isEmpty());
    }

    @Test
    void laXpDeAntesDeLaV13VieneANull() {
        LocalDate hoy = LocalDate.now(MADRID);
        Habito habito = habito();
        Registro viejo = registro(habito, hoy);
        em.persist(new ReversionRegistro(viejo, null, null, 5));
        em.flush();
        em.clear();

        RegistroResumenDTO r = de(habitoService.obtenerDetalle(habito.getHabitoId(), YearMonth.from(hoy)), viejo);
        assertEquals(5, r.getMonedas());
        assertNull(r.getXp());
    }

    @Test
    void unLogroQueYaNoExisteSeSalta() {
        LocalDate hoy = LocalDate.now(MADRID);
        Habito habito = habito();
        Registro registro = registro(habito, hoy);
        ReversionRegistro rev = new ReversionRegistro(registro, 10, null, 20);
        rev.getLogros().add(new ReversionLogro(rev, 987654));
        em.persist(rev);
        em.flush();
        em.clear();

        RegistroResumenDTO r = de(habitoService.obtenerDetalle(habito.getHabitoId(), YearMonth.from(hoy)), registro);
        assertEquals(20, r.getMonedas());
        assertTrue(r.getLogros().isEmpty());
    }
}
