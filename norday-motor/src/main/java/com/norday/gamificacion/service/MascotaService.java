package com.norday.gamificacion.service;

import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.gamificacion.model.AvanceDeHoy;
import com.norday.gamificacion.model.Mascota;
import com.norday.gamificacion.model.dto.AnimoDiaDTO;
import com.norday.gamificacion.model.dto.MascotaDTO;
import com.norday.gamificacion.model.dto.ResultadoExperienciaDTO;
import com.norday.gamificacion.repository.IMascotaDAO;
import com.norday.gamificacion.service.LogroService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.text.BreakIterator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class MascotaService {

    @Autowired
    private IMascotaDAO mascotaDAO;

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private ZonaUsuarioService zonaUsuarioService;

    @Autowired
    private LogroService logroService;

    /** Lo de hoy de todas las apps que usa el usuario, combinado (16-nov-2026). */
    @Autowired
    private CumplimientoCombinado cumplimientoDiario;

    /**
     * Subir de nivel cuesta siempre lo mismo. Con 2 hábitos al día (10 XP)
     * y sin comida: cría el día 7 (nivel 3, 70 XP) y adulta el día 35
     * (nivel 11, 350 XP).
     */
    private static final int XP_POR_NIVEL = 35;

    private int costoNivel(int nivel) {
        return XP_POR_NIVEL;
    }

    private int xpAcumuladoInicioNivel(int nivel) {
        int total = 0;
        for (int n = 2; n <= nivel; n++) {
            total += costoNivel(n);
        }
        return total;
    }

    private int calcularNivel(int xpTotal) {
        int nivel = 1;
        while (xpTotal >= xpAcumuladoInicioNivel(nivel + 1)) {
            nivel++;
        }
        return nivel;
    }

    /**
     * Devuelve un código, no un texto: el cliente lo traduce, igual que hace
     * con categorías, logros y productos. El servidor no elige idioma.
     */
    private String calcularFase(int nivel) {
        if (nivel <= 2) return "HUEVO";
        if (nivel <= 10) return "CRIA";
        return "ADULTO";
    }

    /** Orden de evolución. El índice es lo que hace comparables las fases. */
    private static final List<String> FASES = List.of("HUEVO", "CRIA", "ADULTO");

    /**
     * Si el usuario puede ver esa fase con el nivel que tiene ahora. Vale
     * cualquiera anterior o igual a la real: quien tiene la adulta puede
     * mostrar el huevo, y al revés no.
     *
     * Se comprueba también al leer, no sólo al guardar, porque el nivel puede
     * bajar: restarExperiencia quita la que dio un completado
     * cuando se deshace un completado. La elección se conserva en la BD, así
     * que si el usuario vuelve a subir recupera lo que había elegido.
     */
    private boolean faseDesbloqueada(String fase, int nivel) {
        if (fase == null) return false;
        int pedida = FASES.indexOf(fase);
        if (pedida < 0) return false;
        return pedida <= FASES.indexOf(calcularFase(nivel));
    }

    /**
     * El ánimo. "feliz" se pregunta al vuelo, para que no pueda quedarse
     * desfasado cuando algo deshace el día. Los otros dos sí son históricos:
     * miran cuánto hace que se cumplió por última vez.
     * Sin ningún día completo, la referencia es la fecha de registro: quien
     * acaba de llegar la ve dormida, no triste. Mismo plazo de 3 días.
     * Código, no texto: el cliente lo traduce.
     */
    private String calcularEstado(int usuarioId, LocalDate fechaUltimoDiaCompleto,
                                  LocalDateTime fechaRegistro, ZoneId zona) {
        if (cumplimientoDiario.hoyCumplido(usuarioId)) return "feliz";
        LocalDate referencia = fechaUltimoDiaCompleto;
        if (referencia == null && fechaRegistro != null) {
            // fechaRegistro se guarda en UTC; el "hoy" es el del usuario.
            referencia = fechaRegistro.atZone(ZoneOffset.UTC)
                    .withZoneSameInstant(zona).toLocalDate();
        }
        if (referencia == null) return "triste";
        long dias = ChronoUnit.DAYS.between(referencia, LocalDate.now(zona));
        if (dias < 3) return "dormida";
        return "triste";
    }

    /**
     * El ánimo en cuatro estados. Sale entero de cómo va hoy el usuario, que
     * lo contesta cada app: sin nada en un tiempo, triste; hoy sin empezar,
     * dormida; con el primer paso dado, feliz; con todo completo, exultante.
     * Código, no texto: el cliente lo traduce.
     */
    private String calcularAnimo(int usuarioId) {
        return codigoDeAnimo(cumplimientoDiario.comoVaHoy(usuarioId));
    }

    /** De AvanceDeHoy al código del ánimo: el único sitio, para hoy y para los días siguientes. */
    private static String codigoDeAnimo(AvanceDeHoy avance) {
        return switch (avance) {
            case AUSENTE -> "triste";
            case SIN_EMPEZAR -> "dormida";
            case EMPEZADO -> "feliz";
            case COMPLETO -> "exultante";
        };
    }

    /**
     * El ánimo de cada uno de los próximos días, de mañana (el del usuario, en
     * su zona) en adelante, con las apps juntas y la misma regla que el de hoy.
     */
    private List<AnimoDiaDTO> calcularAnimosSiguientes(int usuarioId, ZoneId zona) {
        LocalDate manana = LocalDate.now(zona).plusDays(1);
        List<AvanceDeHoy> avances = cumplimientoDiario.comoVaLosProximosDias(usuarioId, DIAS_ANIMOS_SIGUIENTES);
        List<AnimoDiaDTO> animos = new ArrayList<>();
        for (int i = 0; i < avances.size(); i++) {
            animos.add(new AnimoDiaDTO(manana.plusDays(i), codigoDeAnimo(avances.get(i))));
        }
        return animos;
    }

    /** Más allá de una semana, el widget se queda con el último. */
    private static final int DIAS_ANIMOS_SIGUIENTES = 7;

    /** La zona del dueño de la mascota: su "hoy" no es el del servidor. */
    private ZoneId zonaDeMascota(Mascota mascota) {
        return zonaUsuarioService.zonaDe(mascota != null ? mascota.getUsuario() : null);
    }

    /** Fila creada perezosamente al primer acceso. */
    public Mascota obtenerOCrear(int usuarioId) {
        Mascota mascota = mascotaDAO.findByUsuarioId(usuarioId);
        if (mascota == null) {
            Usuario usuario = usuarioDAO.findById(usuarioId);
            mascota = new Mascota(usuario);
            mascotaDAO.save(mascota);
        }
        return mascota;
    }

    private MascotaDTO construirDTO(Mascota mascota) {
        int nivel = calcularNivel(mascota.getExperiencia());
        int xpInicioNivel = xpAcumuladoInicioNivel(nivel);
        // La elegida manda si sigue desbloqueada; si no, la que toca por nivel.
        String elegida = mascota.getFaseElegida();
        String faseAMostrar = faseDesbloqueada(elegida, nivel) ? elegida : calcularFase(nivel);
        return new MascotaDTO(
                mascota.getNombre(),
                mascota.getExperiencia(),
                nivel,
                mascota.getExperiencia() - xpInicioNivel,
                costoNivel(nivel + 1),
                faseAMostrar,
                calcularFase(nivel),
                calcularEstado(mascota.getUsuario().getUsuarioId(),
                        mascota.getFechaUltimoDiaCompleto(),
                        mascota.getUsuario().getFechaRegistro(),
                        zonaDeMascota(mascota)),
                calcularAnimo(mascota.getUsuario().getUsuarioId()),
                mascota.getFechaUltimaComida(),
                calcularAnimosSiguientes(mascota.getUsuario().getUsuarioId(), zonaDeMascota(mascota)),
                comidasDeHoy(mascota),
                COMIDAS_POR_DIA
        );
    }

    public MascotaDTO obtenerDTO(int usuarioId) {
        return construirDTO(obtenerOCrear(usuarioId));
    }

    /** El motor no conoce el origen de la XP: los disparadores (completar hábito, usar comida) sí. */
    public ResultadoExperienciaDTO ganarExperiencia(int usuarioId, int cantidad) {
        Mascota mascota = obtenerOCrear(usuarioId);
        int nivelAntes = calcularNivel(mascota.getExperiencia());

        mascota.setExperiencia(mascota.getExperiencia() + cantidad);
        mascotaDAO.update(mascota);

        int nivelDespues = calcularNivel(mascota.getExperiencia());
        boolean subioNivel = nivelDespues > nivelAntes;

        // La fase no se guarda: se deriva del nivel en calcularFase. Al cambiar
        // de fase se descarta la elección: se muestra la fase nueva, que es
        // como el usuario se entera de que ha cambiado. Después puede volver
        // a elegir la que prefiera.
        String faseDespues = calcularFase(nivelDespues);
        if (subioNivel && !calcularFase(nivelAntes).equals(faseDespues)) {
            mascota.setFaseElegida(null);
            mascotaDAO.update(mascota);
        }

        // Los logros de fase, cada vez que gana XP (ver revisarLogrosDeFase).
        // No viajan en ResultadoExperienciaDTO: aparecerán en la Colección al
        // refrescar. La CelebracionNivel ya salta con subioNivel, así que el
        // momento no se queda mudo.
        revisarLogrosDeFase(usuarioId, nivelDespues);

        return new ResultadoExperienciaDTO(subioNivel, nivelDespues, construirDTO(mascota));
    }

    /**
     * Los logros de fase: se tienen con esa fase o una superior (fase ≥ cría
     * → MASCOTA_CRIA; adulta → también MASCOTA_ADULTO), y otorgarSiNoTiene
     * los da una sola vez. Se miran cada vez que la mascota gana XP, no solo
     * al cambiar de fase: deshacer puede retirar MASCOTA_CRIA (va en la
     * reversión de quien lo dio) con la mascota todavía en cría por otra XP,
     * y entonces la fase ya no cambia; y un salto de huevo a adulta de una
     * vez pasa por la cría. Por índice de FASES, sin cablear los niveles 3 y
     * 11.
     *
     * Público para quien da un paso que no da XP (minutos de más, un día ya
     * hecho): también debe devolverlos si la fase los merece, y antes de
     * cerrar lo que mide de ese paso, para que queden en su reversión.
     *
     * Al perder XP (restarExperiencia) no se miran: quien deshace no da
     * logros, y lo siguiente que pase por aquí los devuelve.
     */
    public void revisarLogrosDeFase(int usuarioId) {
        revisarLogrosDeFase(usuarioId, calcularNivel(obtenerOCrear(usuarioId).getExperiencia()));
    }

    private void revisarLogrosDeFase(int usuarioId, int nivel) {
        int indiceFase = FASES.indexOf(calcularFase(nivel));
        if (indiceFase < FASES.indexOf("CRIA")) return;
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return;
        logroService.otorgarSiNoTiene(usuario, "MASCOTA_CRIA");
        if (indiceFase >= FASES.indexOf("ADULTO")) {
            logroService.otorgarSiNoTiene(usuario, "MASCOTA_ADULTO");
        }
    }

    // Poner nombre y elegir fase escriben solo su columna: no bloquean al
    // usuario, y guardar la mascota entera pisaba la XP que se sumaba a la
    // vez (un completado, una comida).
    //
    // El nombre tiene como mucho NOMBRE_MAX caracteres de los que se ven (como
    // los cuenta la app) y se guarda sin los espacios de los extremos.
    public void ponerNombre(int usuarioId, String nuevoNombre) {
        String nombre = nuevoNombre.strip();
        if (caracteres(nombre) > NOMBRE_MAX) {
            throw new IllegalArgumentException(
                    "El nombre de la mascota tiene como mucho " + NOMBRE_MAX + " caracteres");
        }
        Mascota mascota = obtenerOCrear(usuarioId);
        mascotaDAO.actualizarNombre(mascota.getMascotaId(), nombre);
        mascota.setNombre(nombre);
    }

    /** Los caracteres que más cabe en el nombre de la mascota (lo que se ve, no unidades UTF-16). */
    public static final int NOMBRE_MAX = 12;

    /** Cuántos caracteres se ven en el texto: un emoji, también el compuesto, cuenta 1. */
    public static int caracteres(String texto) {
        BreakIterator it = BreakIterator.getCharacterInstance();
        it.setText(texto);
        int total = 0;
        while (it.next() != BreakIterator.DONE) {
            total++;
        }
        return total;
    }

    /**
     * Guarda qué fase quiere ver el usuario. Sólo afecta a la imagen: no toca
     * XP, evolución ni logros. Se rechaza una fase que no exista o que aún no
     * esté desbloqueada — ver la adulta sin haberla ganado sería regalarla.
     */
    public void elegirFase(int usuarioId, String fase) {
        Mascota mascota = obtenerOCrear(usuarioId);
        if (!faseDesbloqueada(fase, calcularNivel(mascota.getExperiencia()))) {
            throw new IllegalArgumentException("Fase no válida o no desbloqueada");
        }
        mascotaDAO.actualizarFaseElegida(mascota.getMascotaId(), fase);
        mascota.setFaseElegida(fase);
    }

    /**
     * Marca hoy como día cumplido. Genérico a propósito: el motor no sabe qué
     * hace falta cumplir —eso lo decide cada app—, solo que se ha cumplido.
     * Idempotente: si ya estaba marcado hoy, no toca la BD.
     */
    public void registrarDiaCompleto(int usuarioId) {
        Mascota mascota = obtenerOCrear(usuarioId);
        LocalDate hoy = LocalDate.now(zonaDeMascota(mascota));
        if (hoy.equals(mascota.getFechaUltimoDiaCompleto())) return;
        mascota.setFechaUltimoDiaCompleto(hoy);
        mascotaDAO.update(mascota);
    }

    /** Las comidas que admite la mascota en un día (3 × 15 XP = 45 XP). */
    public static final int COMIDAS_POR_DIA = 3;

    /**
     * Suma una comida a las de hoy (en la zona del dueño); si la última fue
     * otro día, empieza en 1. No comprueba el tope: quien da de comer lo mira
     * antes con {@link #comidasDeHoy(int)}.
     */
    public void registrarComida(int usuarioId) {
        Mascota mascota = obtenerOCrear(usuarioId);
        int hechas = comidasDeHoy(mascota);
        mascota.setComidasDia(hechas + 1);
        mascota.setFechaUltimaComida(LocalDate.now(zonaDeMascota(mascota)));
        mascotaDAO.update(mascota);
    }

    /** Las comidas de hoy en la zona del dueño: 0 si la última fue otro día. */
    public int comidasDeHoy(int usuarioId) {
        return comidasDeHoy(obtenerOCrear(usuarioId));
    }

    private int comidasDeHoy(Mascota mascota) {
        return LocalDate.now(zonaDeMascota(mascota)).equals(mascota.getFechaUltimaComida())
                ? mascota.getComidasDia() : 0;
    }

    /**
     * Quita XP al deshacer algo que la dio. Resta, no fija un valor: la XP
     * ganada después por otros caminos se conserva. Nunca baja de 0.
     * No retira logros de fase: eso lo hace quien revierte, que sabe cuáles dio.
     */
    public void restarExperiencia(int usuarioId, int cantidad) {
        if (cantidad <= 0) return;
        Mascota mascota = obtenerOCrear(usuarioId);
        mascota.setExperiencia(Math.max(0, mascota.getExperiencia() - cantidad));
        mascotaDAO.update(mascota);
    }

    /** Devuelve la fecha del último día completo a un valor anterior. */
    public void restaurarDiaCompleto(int usuarioId, LocalDate fechaUltimoDiaCompleto) {
        Mascota mascota = obtenerOCrear(usuarioId);
        mascota.setFechaUltimoDiaCompleto(fechaUltimoDiaCompleto);
        mascotaDAO.update(mascota);
    }
}