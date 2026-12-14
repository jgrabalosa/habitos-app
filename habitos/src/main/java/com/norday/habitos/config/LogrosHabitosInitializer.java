package com.norday.habitos.config;

import com.norday.core.model.AppNorday;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Siembra los logros del dominio "hábitos": rachas, volumen de registros,
 * hábitos activos, categorías y notas.
 *
 * La comprobación es por código, fila a fila (igual que el catálogo de
 * productos), y no la guarda todo-o-nada que tenía DataInitializer: los
 * logros viven ahora en dos initializers de módulos distintos, y un
 * findAll().isEmpty() compartido haría que el segundo en arrancar no
 * sembrara nada.
 */
@Component
public class LogrosHabitosInitializer implements CommandLineRunner {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LogrosHabitosInitializer.class);

    @Autowired
    private ILogroDAO logroDAO;

    /** El appId que el core envía en X-Norday-App para esta app. */
    private static final String APP = AppNorday.HABITOS;

    // {codigo, nombre, descripcion, categoria, nivel, puntos}
    private static final String[][] LOGROS = {
            // Inicio
            {"PRIMER_HABITO", "Tu primer hábito propio", "Crea tu primer hábito personalizado", "Inicio", "Facil", "50"},
            {"PRIMERA_CATEGORIA", "Organizado desde el día 1", "Crea tu primera categoría personalizada", "Inicio", "Facil", "50"},
            {"PRIMEROS_PASOS", "Primeros pasos", "Completa tu primer hábito", "Inicio", "Facil", "50"},
            // Constancia
            {"RACHA_3", "A la tercera", "Completa un mismo hábito 3 veces", "Constancia", "Facil", "50"},
            {"RACHA_7", "Ya van siete", "Completa un mismo hábito 7 veces", "Constancia", "Medio", "100"},
            {"RACHA_RECUPERADA", "Resiliencia", "Vuelve a un hábito después de unos días sin hacerlo", "Constancia", "Medio", "100"},
            {"RACHA_10", "Dos dígitos", "Completa un mismo hábito 10 veces", "Constancia", "Medio", "100"},
            {"RACHA_15", "Quince firmes", "Completa un mismo hábito 15 veces", "Constancia", "Medio", "100"},
            {"RACHA_20", "Veinte hechas", "Completa un mismo hábito 20 veces", "Constancia", "Medio", "100"},
            {"RACHA_25", "Cuarto de cien", "Completa un mismo hábito 25 veces", "Constancia", "Medio", "100"},
            {"RACHA_30", "Coge forma", "Completa un mismo hábito 30 veces", "Constancia", "Dificil", "250"},
            {"RACHA_35", "Paso a paso", "Completa un mismo hábito 35 veces", "Constancia", "Medio", "100"},
            {"RACHA_40", "Cuarenta", "Completa un mismo hábito 40 veces", "Constancia", "Medio", "100"},
            {"RACHA_45", "Constancia probada", "Completa un mismo hábito 45 veces", "Constancia", "Medio", "100"},
            {"RACHA_50", "Medio centenar", "Completa un mismo hábito 50 veces", "Constancia", "Dificil", "250"},
            {"RACHA_55", "Sin mirar atrás", "Completa un mismo hábito 55 veces", "Constancia", "Medio", "100"},
            {"RACHA_60", "Sesenta", "Completa un mismo hábito 60 veces", "Constancia", "Medio", "100"},
            {"RACHA_65", "Rutina asentada", "Completa un mismo hábito 65 veces", "Constancia", "Medio", "100"},
            {"RACHA_70", "Setenta", "Completa un mismo hábito 70 veces", "Constancia", "Medio", "100"},
            {"RACHA_75", "Tres cuartos de cien", "Completa un mismo hábito 75 veces", "Constancia", "Medio", "100"},
            {"RACHA_80", "Ochenta", "Completa un mismo hábito 80 veces", "Constancia", "Medio", "100"},
            {"RACHA_85", "Recta final", "Completa un mismo hábito 85 veces", "Constancia", "Medio", "100"},
            {"RACHA_90", "Casi cien", "Completa un mismo hábito 90 veces", "Constancia", "Dificil", "250"},
            {"RACHA_100", "Maestro de la constancia", "Completa un mismo hábito 100 veces", "Constancia", "Dificil", "250"},
            // Provisional hasta la auditoría de puntos (Quim, 4-dic-2026)
            {"RACHA_150", "Ciento cincuenta", "Completa un mismo hábito 150 veces", "Constancia", "Dificil", "250"},
            {"RACHA_200", "Doscientas", "Completa un mismo hábito 200 veces", "Constancia", "Dificil", "250"},
            {"RACHA_250", "Doscientas cincuenta", "Completa un mismo hábito 250 veces", "Constancia", "Dificil", "250"},
            {"RACHA_300", "Trescientas", "Completa un mismo hábito 300 veces", "Constancia", "Dificil", "250"},
            {"RACHA_365", "Leyenda", "Completa un mismo hábito 365 veces", "Constancia", "Dificil", "250"},
            // Ritmo
            {"RITMO_BUENO", "Coge el paso", "Lleva un hábito a «Buen ritmo»", "Ritmo", "Facil", "50"},
            {"RITMO_FUERTE", "A buen paso", "Lleva un hábito a «Gran ritmo»", "Ritmo", "Medio", "100"},
            {"RITMO_IMPARABLE", "Paso firme", "Lleva un hábito a «Imparable»", "Ritmo", "Dificil", "250"},
            {"RITMO_GENERAL_FUERTE", "Todo en marcha", "Lleva tu ritmo general a «Gran ritmo»", "Ritmo", "Medio", "100"},
            {"RITMO_TODOS", "Todos a una", "Ten tres hábitos o más, todos en «Buen ritmo» o por encima", "Ritmo", "Dificil", "250"},
            {"RITMO_VUELTA", "De vuelta", "Sube un hábito de «Retomando» a «Buen ritmo» en una semana", "Ritmo", "Medio", "100"},
            // Volumen
            {"HABITOS_ACTIVOS_3", "Coleccionista de hábitos", "Ten 3 hábitos activos a la vez", "Volumen", "Facil", "50"},
            {"HABITOS_ACTIVOS_5", "Vida equilibrada", "Ten 5 hábitos activos a la vez", "Volumen", "Medio", "100"},
            {"REGISTROS_100", "Cien no es nada", "Alcanza 100 registros completados en total", "Volumen", "Medio", "100"},
            {"REGISTROS_500", "Quinientos y contando", "Alcanza 500 registros completados en total", "Volumen", "Dificil", "250"},
            {"REGISTROS_1000", "Mil pasos", "Alcanza 1000 registros completados en total", "Volumen", "Dificil", "250"},
            // Variedad
            {"CATEGORIAS_3", "Explorador de categorías", "Usa 3 categorías distintas en tus hábitos", "Variedad", "Facil", "50"},
            {"CATEGORIAS_5", "Todoterreno", "Usa 5 categorías distintas", "Variedad", "Medio", "100"},
            // Exploración
            {"PRIMERA_NOTA", "Historias que contar", "Añade una nota a un registro", "Exploración", "Facil", "50"}
    };

    /**
     * Series de medallas: código → {serie, escalón, medalla}. Lo que no esté
     * aquí queda suelto (las tres columnas a null).
     */
    static final Map<String, String[]> SERIES = series();

    private static Map<String, String[]> series() {
        Map<String, String[]> m = new LinkedHashMap<>();
        int[] dias = {3, 7, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 100,
                150, 200, 250, 300, 365};
        for (int d : dias) {
            String medalla = d <= 7 ? "BRONCE" : d <= 30 ? "PLATA" : d <= 100 ? "ORO" : "DIAMANTE";
            m.put("RACHA_" + d, new String[]{"DIAS_HABITO", String.valueOf(d), medalla});
        }
        m.put("REGISTROS_100", new String[]{"REGISTROS", "100", "BRONCE"});
        m.put("REGISTROS_500", new String[]{"REGISTROS", "500", "PLATA"});
        m.put("REGISTROS_1000", new String[]{"REGISTROS", "1000", "ORO"});
        m.put("HABITOS_ACTIVOS_3", new String[]{"HABITOS_ACTIVOS", "3", "BRONCE"});
        m.put("HABITOS_ACTIVOS_5", new String[]{"HABITOS_ACTIVOS", "5", "PLATA"});
        m.put("CATEGORIAS_3", new String[]{"CATEGORIAS", "3", "BRONCE"});
        m.put("CATEGORIAS_5", new String[]{"CATEGORIAS", "5", "PLATA"});
        m.put("RITMO_BUENO", new String[]{"RITMO", "1", "BRONCE"});
        m.put("RITMO_FUERTE", new String[]{"RITMO", "2", "PLATA"});
        m.put("RITMO_IMPARABLE", new String[]{"RITMO", "3", "ORO"});
        return m;
    }

    @Override
    public void run(String... args) {
        int creados = 0;
        int corregidos = 0;
        for (String[] datos : LOGROS) {
            String codigo = datos[0];
            String[] serie = SERIES.get(codigo);
            Logro existente = logroDAO.findByCodigo(codigo);
            if (existente != null) {
                // Ya existe: solo se ponen al día serie, escalón y medalla.
                if (alinear(existente, serie)) {
                    logroDAO.update(existente);
                    corregidos++;
                }
                continue;
            }
            // origenApp explícito: sin él estos logros quedan como genéricos del
            // motor, y el catálogo del motor los daría por retirados al no
            // encontrarlos en SU lista.
            Logro logro = new Logro(datos[0], datos[1], datos[2], datos[3], datos[4],
                    Integer.parseInt(datos[5]), null, APP);
            alinear(logro, serie);
            logroDAO.save(logro);
            creados++;
        }
        if (corregidos > 0) {
            log.info("Logros de hábitos con la serie puesta al día: {}", corregidos);
        }

        if (creados > 0) {
            log.info("Logros de hábitos nuevos creados: {}", creados);
        } else {
            log.info("Logros de hábitos: nada nuevo que crear (todos ya existían).");
        }
    }

    /** Pone serie, escalón y medalla; devuelve true si algo cambió. {@code serie} null = suelto. */
    private static boolean alinear(Logro logro, String[] serie) {
        String s = serie == null ? null : serie[0];
        Integer e = serie == null ? null : Integer.valueOf(serie[1]);
        String m = serie == null ? null : serie[2];
        boolean igual = Objects.equals(logro.getSerie(), s)
                && Objects.equals(logro.getEscalon(), e)
                && Objects.equals(logro.getMedalla(), m);
        if (igual) return false;
        logro.setSerie(s);
        logro.setEscalon(e);
        logro.setMedalla(m);
        return true;
    }
}
