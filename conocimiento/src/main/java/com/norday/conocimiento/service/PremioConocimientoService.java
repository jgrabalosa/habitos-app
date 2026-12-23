package com.norday.conocimiento.service;

import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.core.model.Usuario;
import com.norday.gamificacion.service.LogroService;
import com.norday.gamificacion.service.MascotaService;
import com.norday.gamificacion.service.UsuarioMonedaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lo que pagan una lectura y una respuesta: monedas, XP de Nori y los logros
 * que desbloquean. Las cifras, en ParametrosConocimiento.
 *
 * Quien llama tiene abierta la transacción, el usuario bloqueado desde el
 * principio y la fila ya guardada (para tener su id): así el tope del día se
 * calcula sin que otra petición se cuele, y si algo falla no queda ni la fila
 * ni el premio. Aquí se paga y se apunta en la fila; un reintento con la misma
 * clave devuelve lo apuntado y no paga otra vez.
 */
@Service
public class PremioConocimientoService {

    /** Los orígenes de las monedas en el libro (usuario_moneda). */
    public static final String ORIGEN_LECTURA = "LECTURA_PILDORA";
    public static final String ORIGEN_RESPUESTA = "RESPUESTA_RETO";

    @Autowired
    private ILecturaPildoraDAO lecturaDAO;

    @Autowired
    private IRespuestaRetoDAO respuestaDAO;

    @Autowired
    private UsuarioMonedaService usuarioMonedaService;

    @Autowired
    private MascotaService mascotaService;

    @Autowired
    private LogroService logroService;

    @Autowired
    private LogrosConocimientoService logrosService;

    /** {@code topeAlcanzado}: si con esto el día ha llegado al tope de monedas. */
    public record Premio(int monedas, int xp, List<String> logros, boolean topeAlcanzado) {}

    /** {@code primera}: si es la primera vez que lee esa píldora; releerla no paga. */
    public Premio pagarLectura(Usuario usuario, LecturaPildora lectura, boolean primera) {
        Premio premio = pagar(usuario, lectura.getDia(),
                primera ? ParametrosConocimiento.MONEDAS_LECTURA : 0,
                primera ? ParametrosConocimiento.XP_LECTURA : 0,
                ORIGEN_LECTURA, lectura.getId(), "Píldora de Norday Conocimiento");
        lectura.setPremioMonedas(premio.monedas());
        lectura.setPremioXp(premio.xp());
        lectura.setPremioLogros(textoDeLogros(premio.logros()));
        lectura.setPremioTope(premio.topeAlcanzado());
        return premio;
    }

    /** El premio con esos logros detrás, también en la fila: un reintento contesta lo mismo. */
    public Premio conLogros(LecturaPildora lectura, Premio premio, List<String> mas) {
        if (mas.isEmpty()) {
            return premio;
        }
        List<String> logros = new ArrayList<>(premio.logros());
        logros.addAll(mas);
        lectura.setPremioLogros(textoDeLogros(logros));
        return new Premio(premio.monedas(), premio.xp(), List.copyOf(logros), premio.topeAlcanzado());
    }

    public Premio pagarRespuesta(Usuario usuario, RespuestaReto respuesta) {
        boolean acierto = respuesta.isAcierto();
        Premio premio = pagar(usuario, respuesta.getDia(),
                ParametrosConocimiento.MONEDAS_RESPUESTA + (acierto ? ParametrosConocimiento.MONEDAS_ACIERTO : 0),
                acierto ? ParametrosConocimiento.XP_ACIERTO : 0,
                ORIGEN_RESPUESTA, respuesta.getId(), "Reto de Norday Conocimiento");
        respuesta.setPremioMonedas(premio.monedas());
        respuesta.setPremioXp(premio.xp());
        respuesta.setPremioLogros(textoDeLogros(premio.logros()));
        respuesta.setPremioTope(premio.topeAlcanzado());
        return premio;
    }

    /** El premio tal como quedó en la fila (reintentos). */
    public static Premio guardado(LecturaPildora lectura) {
        return new Premio(lectura.getPremioMonedas(), lectura.getPremioXp(),
                listaDeLogros(lectura.getPremioLogros()), lectura.isPremioTope());
    }

    public static Premio guardado(RespuestaReto respuesta) {
        return new Premio(respuesta.getPremioMonedas(), respuesta.getPremioXp(),
                listaDeLogros(respuesta.getPremioLogros()), respuesta.isPremioTope());
    }

    private Premio pagar(Usuario usuario, LocalDate dia, int quiereMonedas, int quiereXp, String origen,
                         int referenciaId, String descripcion) {
        int usuarioId = usuario.getUsuarioId();
        // Los logros, como «después − antes»: vale porque el usuario está
        // bloqueado y todo lo que concede logros lo bloquea antes.
        Set<String> antes = codigosDeLogros(usuario);
        int[] lecturas = lecturaDAO.premiadoDelDia(usuarioId, dia);
        int[] respuestas = respuestaDAO.premiadoDelDia(usuarioId, dia);
        int monedasDelDia = lecturas[0] + respuestas[0];
        int xpDelDia = lecturas[1] + respuestas[1];
        int monedas = 0;
        int xp = 0;
        // Con el tope de monedas ya alcanzado no se paga nada, tampoco XP: el
        // tope es «lo que paga Conocimiento hoy», no dos contadores sueltos.
        if (monedasDelDia < ParametrosConocimiento.TOPE_MONEDAS_DIA) {
            monedas = recortar(quiereMonedas, monedasDelDia, ParametrosConocimiento.TOPE_MONEDAS_DIA);
            xp = recortar(quiereXp, xpDelDia, ParametrosConocimiento.TOPE_XP_DIA);
        }
        if (monedas > 0) {
            usuarioMonedaService.registrarMovimiento(usuario, monedas, origen, referenciaId, descripcion);
        }
        if (xp > 0) {
            // Concede también los logros de fase de Nori si toca.
            mascotaService.ganarExperiencia(usuarioId, xp);
        }
        // Logros de estado, con la fila y la XP ya dadas. Sus monedas no
        // cuentan para el tope diario y se dan aunque el tope esté alcanzado.
        logrosService.evaluar(usuario, antes);
        List<String> logros = new ArrayList<>(codigosDeLogros(usuario));
        logros.removeAll(antes);
        return new Premio(monedas, xp, List.copyOf(logros),
                monedasDelDia + monedas >= ParametrosConocimiento.TOPE_MONEDAS_DIA);
    }

    /** Lo que se puede pagar de {@code quiere} con {@code yaPagado} de un {@code tope}: nunca negativo. */
    static int recortar(int quiere, int yaPagado, int tope) {
        return Math.max(0, Math.min(quiere, tope - yaPagado));
    }

    private Set<String> codigosDeLogros(Usuario usuario) {
        return new LinkedHashSet<>(logroService.codigosDeUsuario(usuario.getUsuarioId()));
    }

    private static String textoDeLogros(List<String> logros) {
        return logros.isEmpty() ? null : String.join(",", logros);
    }

    private static List<String> listaDeLogros(String texto) {
        return texto == null || texto.isBlank() ? List.of() : List.of(texto.split(","));
    }
}
