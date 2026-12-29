package com.norday.gamificacion.service;

import com.norday.gamificacion.model.AvanceDeHoy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * El cumplimiento de hoy de todas las apps a la vez, para el ánimo de la
 * mascota (16-nov-2026). Spring recolecta las implementaciones de
 * CumplimientoDiarioPort, una por app, igual que los DestinoMinutos.
 *
 * Solo cuentan las apps en uso ({@link CumplimientoDiarioPort#enUso}); si no
 * hay ninguna, las de uso reciente ({@link CumplimientoDiarioPort#usoReciente},
 * 12-dic-2026: probar Focus una vez no cuenta si ya se usa Habits, pero quien
 * solo usa Focus la ve desde la primera sesión); y si tampoco, todas. Sobre
 * ellas:
 * <ul>
 *   <li>COMPLETO si todas lo están: «exultante» es todo lo de hoy hecho;</li>
 *   <li>EMPEZADO si alguna ha empezado o está completa;</li>
 *   <li>AUSENTE si todas lo están;</li>
 *   <li>SIN_EMPEZAR en lo demás.</li>
 * </ul>
 * Con una sola app, la respuesta es la suya, sin cambiar nada: quien solo usa
 * una app ve a la mascota igual que antes.
 *
 * Las que se han probado hace poco sin estar en uso no cuentan para lo de
 * arriba, pero sí la alegran (28-dic-2026): lo hecho hoy en una de ellas es
 * EMPEZADO aunque en las demás no haya nada, y mientras no estén ausentes
 * tampoco es AUSENTE. Nunca bajan el ánimo ({@link #alegrar}).
 *
 * No implementa el puerto a propósito: si lo hiciera, se recolectaría a sí
 * misma.
 */
@Service
public class CumplimientoCombinado {

    @Autowired
    private List<CumplimientoDiarioPort> cumplimientos;

    public AvanceDeHoy comoVaHoy(int usuarioId) {
        List<CumplimientoDiarioPort> cuentan = cumplimientosQueCuentan(usuarioId);
        return alegrar(
                combinar(cuentan.stream().map(c -> c.comoVaHoy(usuarioId)).toList()),
                probadas(usuarioId, cuentan).stream().map(c -> c.comoVaHoy(usuarioId)).toList());
    }

    /** Las de uso reciente que no están entre las que cuentan. */
    private List<CumplimientoDiarioPort> probadas(int usuarioId, List<CumplimientoDiarioPort> cuentan) {
        return cumplimientos.stream()
                .filter(c -> !cuentan.contains(c) && c.usoReciente(usuarioId))
                .toList();
    }

    /**
     * El ánimo de las apps que cuentan, con lo de las probadas: algo hecho en
     * una de ellas es, como poco, EMPEZADO, y una que no está ausente quita
     * el AUSENTE. Solo puede subir, y nunca llega a COMPLETO por aquí.
     */
    public static AvanceDeHoy alegrar(AvanceDeHoy avance, List<AvanceDeHoy> probadas) {
        if (avance == AvanceDeHoy.COMPLETO || avance == AvanceDeHoy.EMPEZADO) return avance;
        if (probadas.stream().anyMatch(a -> a == AvanceDeHoy.EMPEZADO || a == AvanceDeHoy.COMPLETO)) {
            return AvanceDeHoy.EMPEZADO;
        }
        return probadas.stream().allMatch(a -> a == AvanceDeHoy.AUSENTE) ? avance : AvanceDeHoy.SIN_EMPEZAR;
    }

    /**
     * Cómo irá el usuario cada uno de los próximos {@code dias} días (0 =
     * mañana), día a día con {@link #combinar} y {@link #alegrar}, la misma regla que
     * {@link #comoVaHoy}. Las apps que cuentan se miran una sola vez, hoy, para
     * todos los días: no se adivina si alguien dejará de usar una app.
     */
    public List<AvanceDeHoy> comoVaLosProximosDias(int usuarioId, int dias) {
        List<CumplimientoDiarioPort> cuentan = cumplimientosQueCuentan(usuarioId);
        List<List<AvanceDeHoy>> porApp = cuentan.stream()
                .map(c -> c.comoVaLosProximosDias(usuarioId, dias)).toList();
        List<List<AvanceDeHoy>> porProbada = probadas(usuarioId, cuentan).stream()
                .map(c -> c.comoVaLosProximosDias(usuarioId, dias)).toList();
        List<AvanceDeHoy> resultado = new ArrayList<>();
        for (int dia = 0; dia < dias; dia++) {
            int i = dia;
            resultado.add(alegrar(
                    combinar(porApp.stream().map(avances -> avances.get(i)).toList()),
                    porProbada.stream().map(avances -> avances.get(i)).toList()));
        }
        return resultado;
    }

    /** Si todo lo de hoy está hecho en todas las apps que cuentan: la misma regla que COMPLETO. */
    public boolean hoyCumplido(int usuarioId) {
        List<CumplimientoDiarioPort> cuentan = cumplimientosQueCuentan(usuarioId);
        return !cuentan.isEmpty() && cuentan.stream().allMatch(c -> c.hoyCumplido(usuarioId));
    }

    private List<CumplimientoDiarioPort> cumplimientosQueCuentan(int usuarioId) {
        List<CumplimientoDiarioPort> enUso = new ArrayList<>();
        for (CumplimientoDiarioPort cumplimiento : cumplimientos) {
            if (cumplimiento.enUso(usuarioId)) enUso.add(cumplimiento);
        }
        if (!enUso.isEmpty()) return enUso;
        List<CumplimientoDiarioPort> recientes = new ArrayList<>();
        for (CumplimientoDiarioPort cumplimiento : cumplimientos) {
            if (cumplimiento.usoReciente(usuarioId)) recientes.add(cumplimiento);
        }
        return recientes.isEmpty() ? cumplimientos : recientes;
    }

    /** La regla de arriba, sin red ni base de datos. Con una lista vacía, SIN_EMPEZAR. */
    public static AvanceDeHoy combinar(List<AvanceDeHoy> avances) {
        if (avances.isEmpty()) return AvanceDeHoy.SIN_EMPEZAR;
        if (avances.stream().allMatch(a -> a == AvanceDeHoy.COMPLETO)) return AvanceDeHoy.COMPLETO;
        if (avances.stream().anyMatch(a -> a == AvanceDeHoy.EMPEZADO || a == AvanceDeHoy.COMPLETO)) {
            return AvanceDeHoy.EMPEZADO;
        }
        if (avances.stream().allMatch(a -> a == AvanceDeHoy.AUSENTE)) return AvanceDeHoy.AUSENTE;
        return AvanceDeHoy.SIN_EMPEZAR;
    }
}
