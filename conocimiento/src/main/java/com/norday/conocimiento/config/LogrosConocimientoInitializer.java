package com.norday.conocimiento.config;

import com.norday.conocimiento.service.InterruptorRetos;
import com.norday.core.model.AppNorday;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Siembra los logros propios de Norday Conocimiento. Los concede
 * LogrosConocimientoService en cada lectura y cada respuesta.
 *
 * Mismo patrón que el de Focus: por código, fila a fila, y con
 * {@code origenApp = conocimiento} explícito. Sin él serían genéricos del motor
 * y CatalogoGamificacionInitializer los daría por retirados en el siguiente
 * arranque. Con él, el catálogo de otra app no los ve y el de esta sí.
 *
 * El nombre y la descripción son la caída en español: la app traduce por
 * código. Habla Nori, en primera persona. El texto sale antes de conseguir el
 * logro y al celebrarlo, así que tiene que valer para los dos momentos.
 *
 * «Memoria» es la única categoría que no traduce el core v0.73.0: allí sale
 * tal cual, con esa misma palabra.
 */
@Component
public class LogrosConocimientoInitializer implements CommandLineRunner {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LogrosConocimientoInitializer.class);

    private static final String APP = AppNorday.CONOCIMIENTO;

    public static final String PRIMERA_PILDORA = "CONO_PRIMERA_PILDORA";
    public static final String PRIMER_ACIERTO = "CONO_PRIMER_ACIERTO";
    public static final String PRIMER_REPASO = "CONO_PRIMER_REPASO";
    public static final String DE_VUELTA = "CONO_DE_VUELTA";
    public static final String PRIMERA_A_7_DIAS = "CONO_PRIMERA_A_7_DIAS";
    public static final String DEL_FALLO = "CONO_DEL_FALLO";
    public static final String NIVEL_COMPLETO = "CONO_NIVEL_COMPLETO";
    public static final String TRES_RAMAS = "CONO_TRES_RAMAS";
    public static final String RELECTURA = "CONO_RELECTURA";

    public static final String SERIE_MEMORIA = "CONO_MEMORIA";
    public static final String SERIE_ACIERTOS = "CONO_ACIERTOS";
    public static final String SERIE_RACHA = "CONO_RACHA";
    public static final String SERIE_DIAS = "CONO_DIAS";
    public static final String SERIE_PILDORAS = "CONO_PILDORAS";
    public static final String SERIE_RUTAS = "CONO_RUTAS";

    /** Retos distintos recordados tras días sin verlos → código. */
    public static final int[] MEMORIA = {10, 25, 40};
    /** Aciertos en total → código. */
    public static final int[] ACIERTOS = {50, 150, 300};
    /** Días de racha → código. */
    public static final int[] RACHAS = {3, 7, 30};
    /** Días distintos con actividad → código. */
    public static final int[] DIAS = {15, 40, 100};
    /** Píldoras hechas → código. */
    public static final int[] PILDORAS = {10, 20, 30};
    /** Rutas completas → código. */
    public static final int[] RUTAS = {1, 3};

    public static String memoria(int n) { return "CONO_MEMORIA_" + n; }
    public static String aciertos(int n) { return "CONO_" + n + "_ACIERTOS"; }
    public static String racha(int n) { return "CONO_RACHA_" + n; }
    public static String dias(int n) { return "CONO_DIAS_" + n; }
    public static String pildoras(int n) { return "CONO_PILDORAS_" + n; }
    public static String rutas(int n) { return "CONO_RUTAS_" + n; }

    // {codigo, nombre, descripcion, categoria, nivel, puntos}
    static final String[][] LOGROS = {
            // Inicio
            {PRIMERA_PILDORA, "Primera píldora", "Termina tu primera píldora. Me la guardo de recuerdo.", "Inicio", "Facil", "50"},
            {PRIMER_ACIERTO, "Primer acierto", "Acierta tu primer reto. Yo aplaudo.", "Inicio", "Facil", "50"},
            {PRIMER_REPASO, "Te acordabas", "Acierta un reto de los que te traigo días después.", "Inicio", "Facil", "50"},
            // Constancia: la racha (con sus protectores) y los días, seguidos o no
            {racha(3), "Tres días de curiosidad", "Lee o repasa 3 días seguidos. Yo llevo la cuenta.", "Constancia", "Facil", "50"},
            {racha(7), "Una semana de curiosidad", "Llega a una racha de 7 días. Si se escapa uno, uso un protector.", "Constancia", "Medio", "100"},
            {racha(30), "Un mes de curiosidad", "Llega a una racha de 30 días. Si falta alguno, tiro de protectores.", "Constancia", "Dificil", "250"},
            {dias(15), "Quince días contigo", "Lee o repasa 15 días distintos. Los cuento todos, seguidos o no.", "Constancia", "Facil", "50"},
            {dias(40), "Cuarenta días contigo", "Lee o repasa 40 días distintos. No hace falta que sean seguidos.", "Constancia", "Medio", "100"},
            {dias(100), "Cien días contigo", "Lee o repasa 100 días distintos, a tu ritmo. Yo no tengo prisa.", "Constancia", "Dificil", "250"},
            {DE_VUELTA, "Qué alegría verte", "Vuelve después de unos días fuera. Te guardo el sitio.", "Constancia", "Facil", "50"},
            // Memoria: lo que se recuerda días después
            {PRIMERA_A_7_DIAS, "Una semana después", "Acierta a la primera un reto 7 días o más después de leer su píldora. Yo te lo guardo.", "Memoria", "Medio", "100"},
            {memoria(10), "Se te queda", "Recuerda 10 retos tras 7 días o más sin verlos. Yo te los traigo.", "Memoria", "Facil", "50"},
            {memoria(25), "Bien guardado", "Recuerda 25 retos tras 7 días o más sin verlos. De eso va esto.", "Memoria", "Medio", "100"},
            {memoria(40), "Esto ya es tuyo", "Recuerda 40 retos tras 7 días o más sin verlos. Yo solo pregunto.", "Memoria", "Dificil", "250"},
            {DEL_FALLO, "Ahora sí", "Acierta un reto que antes fallaste. Es mi logro favorito.", "Memoria", "Facil", "50"},
            // Volumen
            {aciertos(50), "Memoria en forma", "Acierta 50 retos. Los apunto uno a uno.", "Volumen", "Medio", "100"},
            {aciertos(150), "Memoria de elefante", "Acierta 150 retos. Voy a necesitar otra libreta.", "Volumen", "Medio", "100"},
            {aciertos(300), "Trescientos aciertos", "Acierta 300 retos. Los tengo todos apuntados.", "Volumen", "Medio", "100"},
            {pildoras(10), "Diez píldoras", "Termina 10 píldoras con su reto. Voy haciendo sitio.", "Volumen", "Medio", "100"},
            {pildoras(20), "Veinte píldoras", "Termina 20 píldoras con su reto. Me hace falta otra balda.", "Volumen", "Medio", "100"},
            {pildoras(30), "Treinta píldoras", "Termina 30 píldoras con su reto. Menuda colección tenemos.", "Volumen", "Medio", "100"},
            {NIVEL_COMPLETO, "Nivel completo", "Termina todas las píldoras de un nivel que tenga 3 o más. Te espero al final.", "Volumen", "Medio", "100"},
            {rutas(1), "Ruta completa", "Termina una ruta entera, de 5 píldoras o más. Voy contigo.", "Volumen", "Medio", "100"},
            {rutas(3), "Tres rutas", "Termina 3 rutas enteras, de 5 píldoras o más. Ya me sé el camino.", "Volumen", "Medio", "100"},
            // Variedad y exploración
            {TRES_RAMAS, "Tres ramas", "Termina una píldora en 3 ramas distintas. Me gusta variar.", "Variedad", "Medio", "100"},
            {RELECTURA, "Otra vez, otro día", "Relee otro día una píldora que ya terminaste. Siempre pillo algo nuevo.", "Exploración", "Facil", "50"},
    };

    /**
     * Los que piden contestar retos. Con los retos apagados nadie los puede
     * ganar, así que no están activos: no salen en la lista ni se conceden.
     * Quien ya tenga uno lo conserva.
     */
    static final Set<String> DE_RETOS = Set.of(PRIMER_ACIERTO, PRIMER_REPASO, PRIMERA_A_7_DIAS, DEL_FALLO,
            memoria(10), memoria(25), memoria(40), aciertos(50), aciertos(150), aciertos(300));

    /** Medallas de cada escalón, en su orden. */
    private static final String[] MEDALLAS = {"BRONCE", "PLATA", "ORO"};

    /**
     * Series de medallas: código → {serie, escalón, medalla}. Lo que no esté
     * aquí queda suelto (las tres columnas a null).
     */
    static final Map<String, String[]> SERIES = series();

    private static Map<String, String[]> series() {
        Map<String, String[]> m = new LinkedHashMap<>();
        serie(m, SERIE_MEMORIA, MEMORIA, LogrosConocimientoInitializer::memoria);
        serie(m, SERIE_ACIERTOS, ACIERTOS, LogrosConocimientoInitializer::aciertos);
        serie(m, SERIE_RACHA, RACHAS, LogrosConocimientoInitializer::racha);
        serie(m, SERIE_DIAS, DIAS, LogrosConocimientoInitializer::dias);
        serie(m, SERIE_PILDORAS, PILDORAS, LogrosConocimientoInitializer::pildoras);
        serie(m, SERIE_RUTAS, RUTAS, LogrosConocimientoInitializer::rutas);
        return m;
    }

    private static void serie(Map<String, String[]> m, String serie, int[] escalones, IntFunction<String> codigo) {
        for (int i = 0; i < escalones.length; i++) {
            m.put(codigo.apply(escalones[i]), new String[]{serie, String.valueOf(escalones[i]), MEDALLAS[i]});
        }
    }

    @Autowired
    private ILogroDAO logroDAO;

    @Autowired
    private InterruptorRetos retos;

    @Override
    public void run(String... args) {
        int creados = 0;
        int corregidos = 0;
        for (String[] datos : LOGROS) {
            String[] serie = SERIES.get(datos[0]);
            boolean activo = retos.activos() || !DE_RETOS.contains(datos[0]);
            Logro existente = logroDAO.findByCodigo(datos[0]);
            if (existente != null) {
                // Ya existe: solo se ponen al día serie, escalón, medalla y si está activo.
                if (alinear(existente, serie, activo)) {
                    logroDAO.update(existente);
                    corregidos++;
                }
                continue;
            }
            Logro nuevo = new Logro(datos[0], datos[1], datos[2], datos[3], datos[4],
                    Integer.parseInt(datos[5]), null, APP);
            alinear(nuevo, serie, activo);
            logroDAO.save(nuevo);
            creados++;
        }
        if (corregidos > 0) {
            log.info("Logros de Norday Conocimiento puestos al día (serie o activo): {}", corregidos);
        }
        if (creados > 0) {
            log.info("Logros de Norday Conocimiento nuevos creados: {}", creados);
        } else {
            log.info("Logros de Norday Conocimiento: nada nuevo que crear (todos ya existían).");
        }
    }

    /** Pone serie, escalón, medalla y activo; devuelve true si algo cambió. {@code serie} null = suelto. */
    private static boolean alinear(Logro logro, String[] serie, boolean activo) {
        String s = serie == null ? null : serie[0];
        Integer e = serie == null ? null : Integer.valueOf(serie[1]);
        String m = serie == null ? null : serie[2];
        boolean igual = Objects.equals(logro.getSerie(), s)
                && Objects.equals(logro.getEscalon(), e)
                && Objects.equals(logro.getMedalla(), m)
                && logro.isActivo() == activo;
        if (igual) return false;
        logro.setSerie(s);
        logro.setEscalon(e);
        logro.setMedalla(m);
        logro.setActivo(activo);
        return true;
    }
}
