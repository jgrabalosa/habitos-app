package com.norday.core;

import com.norday.core.model.EstadoRepaso;
import com.norday.core.model.NotaRepaso;
import com.norday.core.model.ResultadoRepaso;
import com.norday.core.service.ProgramadorRepaso;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static com.norday.core.model.NotaRepaso.BIEN;
import static com.norday.core.model.NotaRepaso.OTRA_VEZ;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * El port de FSRS da lo mismo que py-fsrs 6.3.4 (parámetros por defecto,
 * retención 0,9, sin pasos de aprendizaje, sin azar, máximo 180 días). Los
 * valores salen de ejecutar py-fsrs, no de esta clase.
 */
class ProgramadorRepasoTest {

    private static final double TOLERANCIA = 1e-4;

    private final ProgramadorRepaso programador = new ProgramadorRepaso();

    /** Un repaso: la nota, los días desde el anterior y lo que da py-fsrs. */
    record Paso(NotaRepaso nota, long diasDesde, double estabilidad, double dificultad, int dias) {}

    static Stream<Arguments> secuencias() {
        return Stream.of(
                Arguments.of("BBBBB", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(BIEN, 2, 10.964332, 2.111214, 11),
                        new Paso(BIEN, 11, 46.280217, 2.104331, 46),
                        new Paso(BIEN, 46, 162.862202, 2.097455, 163),
                        new Paso(BIEN, 163, 497.447194, 2.090586, 180))),
                Arguments.of("B x9 (tope 180)", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(BIEN, 2, 10.964332, 2.111214, 11),
                        new Paso(BIEN, 11, 46.280217, 2.104331, 46),
                        new Paso(BIEN, 46, 162.862202, 2.097455, 163),
                        new Paso(BIEN, 163, 497.447194, 2.090586, 180),
                        new Paso(BIEN, 180, 877.213124, 2.083724, 180),
                        new Paso(BIEN, 180, 1246.099134, 2.076869, 180),
                        new Paso(BIEN, 180, 1603.807470, 2.070020, 180),
                        new Paso(BIEN, 180, 1952.157736, 2.063179, 180))),
                Arguments.of("O", List.of(
                        new Paso(OTRA_VEZ, 0, 0.212000, 6.413300, 1))),
                Arguments.of("OB", List.of(
                        new Paso(OTRA_VEZ, 0, 0.212000, 6.413300, 1),
                        new Paso(BIEN, 1, 1.886788, 6.402115, 2))),
                Arguments.of("OOB", List.of(
                        new Paso(OTRA_VEZ, 0, 0.212000, 6.413300, 1),
                        new Paso(OTRA_VEZ, 1, 0.100886, 8.806304, 1),
                        new Paso(BIEN, 1, 0.683207, 8.792727, 1))),
                Arguments.of("BOB", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(OTRA_VEZ, 2, 0.607580, 7.394503, 1),
                        new Paso(BIEN, 1, 2.400404, 7.382337, 2))),
                Arguments.of("BBOBB", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(BIEN, 2, 10.964332, 2.111214, 11),
                        new Paso(OTRA_VEZ, 11, 1.538337, 7.392238, 2),
                        new Paso(BIEN, 2, 4.876260, 7.380074, 5),
                        new Paso(BIEN, 5, 12.311686, 7.367923, 12))),
                Arguments.of("BB con 10 dias de retraso", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(BIEN, 12, 27.078176, 2.111214, 27))),
                Arguments.of("BO con 20 dias de retraso", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(OTRA_VEZ, 22, 0.861826, 7.394503, 1))),
                Arguments.of("B y B el mismo dia (+2 h)", List.of(
                        new Paso(BIEN, 0, 2.306500, 2.118104, 2),
                        new Paso(BIEN, 0, 2.306500, 2.111214, 2))),
                Arguments.of("O y B el mismo dia (+2 h)", List.of(
                        new Paso(OTRA_VEZ, 0, 0.212000, 6.413300, 1),
                        new Paso(BIEN, 0, 0.246689, 6.402115, 1))),
                Arguments.of("OOOOB", List.of(
                        new Paso(OTRA_VEZ, 0, 0.212000, 6.413300, 1),
                        new Paso(OTRA_VEZ, 1, 0.100886, 8.806304, 1),
                        new Paso(OTRA_VEZ, 1, 0.055035, 9.592869, 1),
                        new Paso(OTRA_VEZ, 1, 0.033369, 9.851407, 1),
                        new Paso(BIEN, 1, 0.202489, 9.836784, 1)))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("secuencias")
    void daLoMismoQuePyFsrs(String nombre, List<Paso> pasos) {
        EstadoRepaso estado = null;
        for (int i = 0; i < pasos.size(); i++) {
            Paso paso = pasos.get(i);
            ResultadoRepaso r = programador.repasar(estado, paso.nota(), paso.diasDesde());
            String donde = nombre + ", repaso " + (i + 1);
            assertEquals(paso.estabilidad(), r.estado().estabilidad(), TOLERANCIA, donde);
            assertEquals(paso.dificultad(), r.estado().dificultad(), TOLERANCIA, donde);
            assertEquals(paso.dias(), r.dias(), donde);
            estado = r.estado();
        }
    }

    @Test
    void laPrimeraVezNoMiraLosDias() {
        assertEquals(programador.repasar(null, BIEN, 0), programador.repasar(null, BIEN, 40));
    }

    @Test
    void unosDiasNegativosCuentanComoElMismoDia() {
        EstadoRepaso estado = programador.repasar(null, OTRA_VEZ, 0).estado();
        assertEquals(programador.repasar(estado, BIEN, 0), programador.repasar(estado, BIEN, -3));
    }

    @Test
    void repasarNoCambiaElEstadoQueRecibe() {
        EstadoRepaso estado = new EstadoRepaso(10, 5);
        programador.repasar(estado, OTRA_VEZ, 10);
        assertEquals(new EstadoRepaso(10, 5), estado);
    }
}
