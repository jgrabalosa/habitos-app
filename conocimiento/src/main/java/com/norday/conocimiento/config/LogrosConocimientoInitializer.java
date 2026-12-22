package com.norday.conocimiento.config;

import com.norday.core.model.AppNorday;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Siembra los nueve logros propios de Norday Conocimiento. Los concede
 * LogrosConocimientoService en cada lectura y cada respuesta.
 *
 * Mismo patrón que el de Focus: por código, fila a fila, y con
 * {@code origenApp = conocimiento} explícito. Sin él serían genéricos del motor
 * y CatalogoGamificacionInitializer los daría por retirados en el siguiente
 * arranque. Con él, el catálogo de otra app no los ve y el de esta sí.
 *
 * Van sueltos, sin serie ni medalla. El nombre y la descripción son la caída
 * en español: la app traduce por código. Las categorías son las que ya traduce
 * el paquete de Flutter (Inicio, Constancia, Volumen, Variedad).
 */
@Component
public class LogrosConocimientoInitializer implements CommandLineRunner {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LogrosConocimientoInitializer.class);

    private static final String APP = AppNorday.CONOCIMIENTO;

    public static final String PRIMERA_PILDORA = "CONO_PRIMERA_PILDORA";
    public static final String PRIMER_ACIERTO = "CONO_PRIMER_ACIERTO";
    public static final String RACHA_3 = "CONO_RACHA_3";
    public static final String RACHA_7 = "CONO_RACHA_7";
    public static final String RACHA_30 = "CONO_RACHA_30";
    public static final String PILDORAS_10 = "CONO_PILDORAS_10";
    public static final String ACIERTOS_50 = "CONO_50_ACIERTOS";
    public static final String NIVEL_COMPLETO = "CONO_NIVEL_COMPLETO";
    public static final String TRES_RAMAS = "CONO_TRES_RAMAS";

    // {codigo, nombre, descripcion, categoria, nivel, puntos}
    static final String[][] LOGROS = {
            {PRIMERA_PILDORA, "Primera píldora", "Termina de leer tu primera píldora", "Inicio", "Facil", "50"},
            {PRIMER_ACIERTO, "A la primera", "Acierta tu primer reto", "Inicio", "Facil", "50"},
            {RACHA_3, "Tres días de curiosidad", "Lee o repasa 3 días seguidos", "Constancia", "Facil", "50"},
            {RACHA_7, "Una semana de curiosidad", "Lee o repasa 7 días seguidos", "Constancia", "Medio", "100"},
            {RACHA_30, "Un mes de curiosidad", "Lee o repasa 30 días seguidos", "Constancia", "Dificil", "250"},
            {PILDORAS_10, "Diez píldoras", "Completa 10 píldoras con su reto", "Volumen", "Medio", "100"},
            {ACIERTOS_50, "Memoria en forma", "Acierta 50 retos", "Volumen", "Medio", "100"},
            {NIVEL_COMPLETO, "Nivel completo", "Completa todas las píldoras de un nivel de una ruta", "Volumen", "Medio", "100"},
            {TRES_RAMAS, "Tres ramas", "Completa al menos una píldora en 3 ramas", "Variedad", "Medio", "100"},
    };

    @Autowired
    private ILogroDAO logroDAO;

    @Override
    public void run(String... args) {
        int creados = 0;
        for (String[] datos : LOGROS) {
            if (logroDAO.findByCodigo(datos[0]) != null) {
                continue;
            }
            logroDAO.save(new Logro(datos[0], datos[1], datos[2], datos[3], datos[4],
                    Integer.parseInt(datos[5]), null, APP));
            creados++;
        }
        if (creados > 0) {
            log.info("Logros de Norday Conocimiento nuevos creados: {}", creados);
        } else {
            log.info("Logros de Norday Conocimiento: nada nuevo que crear (todos ya existían).");
        }
    }
}
