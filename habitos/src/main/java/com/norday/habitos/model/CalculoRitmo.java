package com.norday.habitos.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * El cálculo del ritmo, sin efectos: no lee la base de datos ni el reloj.
 *
 * El ritmo va de 0 a 1. Al cerrar cada periodo se acerca al crédito de ese
 * periodo —cuánto del objetivo se hizo—, más deprisa si sube que si baja.
 * Un periodo que sigue abierto no lo mueve: solo se cierran los que ya han
 * terminado.
 */
public final class CalculoRitmo {

    private CalculoRitmo() {}

    /**
     * Un ancla puesta al día. {@code valor} es el ritmo vigente hoy.
     * {@code valorAncla} y {@code desdeAncla} son el ancla que se puede
     * guardar: el ritmo al empezar el día {@code desdeAncla}, con todo lo
     * anterior ya calculado.
     */
    public record RitmoAlDia(double valor, double valorAncla, LocalDate desdeAncla) {}

    /** El ritmo de un hábito y cuánto pesa en el ritmo general, de 0 a 1. */
    public record RitmoConPeso(double ritmo, double peso) {}

    /** Un ritmo leído: el de hoy y el de hace siete días, para poder decir hacia dónde va. */
    public record RitmoLeido(double valor, double haceUnaSemana) {
        public Tendencia tendencia() {
            return CalculoRitmo.tendencia(valor, haceUnaSemana);
        }
    }

    /**
     * Cuánto del objetivo se hizo en un periodo, de 0 a 1. Lo parcial cuenta
     * en proporción (3 de 4 vale 0,75) y pasarse del objetivo no suma más.
     * Un objetivo menor que 1 se trata como 1.
     */
    public static double credito(int hechos, int objetivo) {
        return credito((double) hechos, objetivo);
    }

    /** Igual, con lo hecho en unidades que pueden ser parciales (días a medias de un hábito de minutos). */
    public static double credito(double hechos, int objetivo) {
        if (hechos <= 0) return 0.0;
        return Math.min(1.0, hechos / Math.max(1, objetivo));
    }

    /**
     * El ritmo tras cerrar un periodo con ese crédito. Si el periodo fue
     * mejor que el ritmo, sube con la semivida corta; si fue peor, baja con
     * la larga.
     */
    public static double cerrarPeriodo(double ritmo, double credito, Frecuencia frecuencia) {
        double semivida = credito >= ritmo
                ? ParametrosRitmo.SEMIVIDA_AL_SUBIR_DIAS
                : ParametrosRitmo.SEMIVIDA_AL_BAJAR_DIAS;
        return ritmo + velocidad(semivida, frecuencia.diasDelPeriodo()) * (credito - ritmo);
    }

    /** El ritmo tras cerrar varios periodos seguidos, del más antiguo al más reciente. */
    public static double cerrarPeriodos(double ritmo, List<Double> creditos, Frecuencia frecuencia) {
        double actual = ritmo;
        for (double credito : creditos) {
            actual = cerrarPeriodo(actual, credito, frecuencia);
        }
        return actual;
    }

    /**
     * Pone al día un ancla: cierra, en orden, todos los periodos que ya han
     * terminado desde {@code desde}. El periodo que contiene {@code hoy}
     * sigue abierto y no cuenta.
     *
     * Tres reglas:
     * - Un periodo semanal cuenta la semana entera, aunque el ancla caiga a
     *   mitad de semana: por eso se empieza en el inicio del periodo de
     *   {@code desde}, no en {@code desde}.
     * - El primer periodo de un hábito —el que contiene {@code fechaInicio}—
     *   solo puede subir el ritmo. Un hábito casi nunca nace al empezar un
     *   periodo, y no había tiempo de cumplirlo entero.
     * - El ancla avanza hasta el lunes de la semana de {@code hoy} y no más:
     *   solo se puede marcar o deshacer dentro de la semana en curso, así
     *   que lo anterior ya no cambia y lo de esta semana todavía puede.
     *
     * @param fechasHechas una fecha por cada vez que se hizo el hábito (se
     *                     repite si un día se hizo varias veces)
     */
    public static RitmoAlDia alDia(double valor, LocalDate desde, Frecuencia frecuencia, int objetivo,
                                   LocalDate fechaInicio, Collection<LocalDate> fechasHechas,
                                   LocalDate hoy) {
        Map<LocalDate, Double> vecesPorDia = new HashMap<>();
        for (LocalDate fecha : fechasHechas) {
            vecesPorDia.merge(fecha, 1.0, Double::sum);
        }
        return alDiaPorUnidades(valor, desde, frecuencia, objetivo, fechaInicio, vecesPorDia, hoy);
    }

    /**
     * Igual que {@link #alDia}, con lo hecho cada día ya en unidades de la
     * meta (ver {@link Objetivo#unidadesParcialesDelDia}): en un hábito de
     * veces, las veces; en uno de minutos, min(1, minutos / objetivo), así
     * que un día a medias cuenta en proporción. El crédito del periodo es la
     * suma de sus días entre {@code objetivo}, limitado a 1: en un diario de
     * minutos (meta 1), el del día; en un semanal de minutos, la suma de los
     * créditos diarios entre los días por semana.
     */
    public static RitmoAlDia alDiaPorUnidades(double valor, LocalDate desde, Frecuencia frecuencia, int objetivo,
                                              LocalDate fechaInicio, Map<LocalDate, Double> unidadesPorDia,
                                              LocalDate hoy) {
        Objetivo siempre = new Objetivo(frecuencia, objetivo, null);
        return alDiaPorUnidades(valor, desde, dia -> siempre, fechaInicio, unidadesPorDia, hoy);
    }

    /**
     * Igual, con el objetivo de cada periodo: la frecuencia y la meta las
     * da {@code objetivoEl} en el primer día del periodo, no el objetivo de
     * hoy. Tras un cambio de objetivo, los periodos de antes se siguen
     * juzgando con el que tenían (el ritmo de hace siete días no cambia por
     * cambiar hoy la meta). Un cambio de frecuencia solo entra en vigor un
     * lunes o en la fecha de inicio del hábito (que entonces es su única
     * versión), así que una semana nunca mezcla dos frecuencias. Aun así, un
     * periodo nunca empieza antes del cursor: si un cambio cayera a mitad de
     * semana, la semana del cambio no vuelve al lunes a contar otra vez días
     * ya cerrados con la frecuencia de antes.
     */
    public static RitmoAlDia alDiaPorUnidades(double valor, LocalDate desde,
                                              java.util.function.Function<LocalDate, Objetivo> objetivoEl,
                                              LocalDate fechaInicio, Map<LocalDate, Double> unidadesPorDia,
                                              LocalDate hoy) {
        LocalDate lunesDeEstaSemana = hoy.with(DayOfWeek.MONDAY);

        double actual = valor;
        double valorAncla = valor;
        LocalDate desdeAncla = desde;
        LocalDate cursor = objetivoEl.apply(desde).frecuencia().rangoPeriodo(desde)[0];
        while (true) {
            Objetivo objetivo = objetivoEl.apply(cursor);
            Frecuencia frecuencia = objetivo.frecuencia();
            LocalDate[] periodo = frecuencia.rangoPeriodo(cursor);
            if (periodo[0].isBefore(cursor)) periodo[0] = cursor;
            if (!periodo[1].isBefore(hoy)) break; // sigue abierto: no mueve el ritmo

            double hechos = 0.0;
            for (LocalDate dia = periodo[0]; !dia.isAfter(periodo[1]); dia = dia.plusDays(1)) {
                hechos += unidadesPorDia.getOrDefault(dia, 0.0);
            }
            double credito = credito(hechos, objetivo.meta());
            double siguiente = cerrarPeriodo(actual, credito, frecuencia);
            boolean esElPrimero = fechaInicio != null
                    && !fechaInicio.isBefore(periodo[0]) && !fechaInicio.isAfter(periodo[1]);
            if (esElPrimero && siguiente < actual) siguiente = actual;
            actual = siguiente;

            cursor = periodo[1].plusDays(1);
            if (!cursor.isAfter(lunesDeEstaSemana)) {
                valorAncla = actual;
                desdeAncla = cursor;
            }
        }
        return new RitmoAlDia(actual, valorAncla, desdeAncla);
    }

    /** El nivel de un ritmo, de 1 a 5. */
    public static int nivel(double ritmo) {
        if (ritmo >= ParametrosRitmo.NIVEL_5_DESDE) return 5;
        if (ritmo >= ParametrosRitmo.NIVEL_4_DESDE) return 4;
        if (ritmo >= ParametrosRitmo.NIVEL_3_DESDE) return 3;
        if (ritmo >= ParametrosRitmo.NIVEL_2_DESDE) return 2;
        return 1;
    }

    /**
     * Cuánto pesa un hábito en el ritmo general, de 0 a 1. El día que se crea
     * no pesa nada y va ganando peso cada día, hasta contar como los demás.
     * Sin fecha de inicio cuenta entero.
     */
    public static double pesoEnElGeneral(LocalDate fechaInicio, LocalDate hoy) {
        if (fechaInicio == null) return 1.0;
        long dias = ChronoUnit.DAYS.between(fechaInicio, hoy);
        if (dias <= 0) return 0.0;
        return Math.min(1.0, (double) dias / ParametrosRitmo.DIAS_DE_ENTRADA_EN_EL_GENERAL);
    }

    /**
     * El ritmo general: la media de los ritmos según su peso. Una sola
     * fuente —los ritmos de los hábitos—, para que ningún fallo se cuente
     * dos veces.
     *
     * Si ninguno pesa todavía (todos recién creados), es su media normal:
     * tiene que haber algo que enseñar desde el primer día. Sin hábitos no
     * hay ritmo general.
     */
    public static OptionalDouble general(Collection<RitmoConPeso> ritmos) {
        if (ritmos.isEmpty()) return OptionalDouble.empty();

        double sumaConPeso = 0.0;
        double pesos = 0.0;
        double sumaSimple = 0.0;
        for (RitmoConPeso ritmo : ritmos) {
            sumaConPeso += ritmo.ritmo() * ritmo.peso();
            pesos += ritmo.peso();
            sumaSimple += ritmo.ritmo();
        }
        if (pesos <= 0.0) return OptionalDouble.of(sumaSimple / ritmos.size());
        return OptionalDouble.of(sumaConPeso / pesos);
    }

    /**
     * Hacia dónde va un ritmo: sube, baja o se mantiene respecto al de hace
     * siete días. Se mira una semana y no el último día para que un fallo
     * suelto no cambie el mensaje.
     */
    public static Tendencia tendencia(double ahora, double haceUnaSemana) {
        double cambio = ahora - haceUnaSemana;
        if (cambio >= ParametrosRitmo.TENDENCIA_SUBE_DESDE) return Tendencia.SUBE;
        if (cambio <= -ParametrosRitmo.TENDENCIA_BAJA_DESDE) return Tendencia.BAJA;
        return Tendencia.IGUAL;
    }

    /** Qué parte de la distancia al crédito se recorre en un periodo de esos días. */
    private static double velocidad(double semividaDias, int diasDelPeriodo) {
        return 1.0 - Math.pow(0.5, diasDelPeriodo / semividaDias);
    }

    // Niveles que piden los logros de ritmo. Las palabras las pone la app:
    // 3 es "Buen ritmo", 4 "Gran ritmo" y 5 "Imparable"; 1 es "Retomando".
    private static final int NIVEL_BUEN_RITMO = 3;
    private static final int NIVEL_GRAN_RITMO = 4;
    private static final int NIVEL_IMPARABLE = 5;
    private static final int NIVEL_RETOMANDO = 1;

    /** El nivel más alto entre unos ritmos; 0 sin ninguno. De aquí salen los logros RITMO_BUENO, _FUERTE e _IMPARABLE. */
    public static int mejorNivel(Collection<RitmoLeido> ritmos) {
        int mejor = 0;
        for (RitmoLeido ritmo : ritmos) {
            mejor = Math.max(mejor, nivel(ritmo.valor()));
        }
        return mejor;
    }

    /**
     * El mejor nivel de unos ritmos en la escala de los escalones de la serie
     * RITMO: 0 si ninguno llega a «Buen ritmo», 1 «Buen ritmo», 2 «Gran
     * ritmo», 3 «Imparable». Es el escalón del último de los tres logros de
     * ritmo de hábito que se cumplen en {@link #logrosDeRitmo}.
     */
    public static int escalonDeRitmo(Collection<RitmoLeido> ritmos) {
        int mejor = mejorNivel(ritmos);
        if (mejor >= NIVEL_IMPARABLE) return 3;
        if (mejor >= NIVEL_GRAN_RITMO) return 2;
        if (mejor >= NIVEL_BUEN_RITMO) return 1;
        return 0;
    }

    /**
     * Los códigos de los logros de ritmo cuya condición se cumple ahora, a
     * partir de los ritmos de los hábitos activos y del ritmo general. No
     * mira cuáles tiene ya el usuario: eso lo decide quien los concede.
     *
     * Ninguno premia mantener un nivel durante un tiempo: todos se cumplen
     * al llegar. "De vuelta" (RITMO_VUELTA) compara con hace siete días
     * porque no se guarda por qué niveles ha pasado un ritmo: premia subir
     * de "Retomando" a "Buen ritmo" en una semana.
     */
    public static List<String> logrosDeRitmo(Collection<RitmoLeido> ritmos, Optional<RitmoLeido> general) {
        List<String> cumplidos = new ArrayList<>();
        int mejorNivel = mejorNivel(ritmos);
        boolean todosConBuenRitmo = true;
        boolean algunoHaVuelto = false;
        for (RitmoLeido ritmo : ritmos) {
            int nivelDeHoy = nivel(ritmo.valor());
            if (nivelDeHoy < NIVEL_BUEN_RITMO) {
                todosConBuenRitmo = false;
            } else if (nivel(ritmo.haceUnaSemana()) == NIVEL_RETOMANDO) {
                algunoHaVuelto = true;
            }
        }

        if (mejorNivel >= NIVEL_BUEN_RITMO) cumplidos.add("RITMO_BUENO");
        if (mejorNivel >= NIVEL_GRAN_RITMO) cumplidos.add("RITMO_FUERTE");
        if (mejorNivel >= NIVEL_IMPARABLE) cumplidos.add("RITMO_IMPARABLE");
        if (general.isPresent() && nivel(general.get().valor()) >= NIVEL_GRAN_RITMO) {
            cumplidos.add("RITMO_GENERAL_FUERTE");
        }
        if (todosConBuenRitmo && ritmos.size() >= ParametrosRitmo.HABITOS_PARA_TODOS_A_UNA) {
            cumplidos.add("RITMO_TODOS");
        }
        if (algunoHaVuelto) cumplidos.add("RITMO_VUELTA");
        return cumplidos;
    }
}
