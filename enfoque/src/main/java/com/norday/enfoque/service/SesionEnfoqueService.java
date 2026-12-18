package com.norday.enfoque.service;

import com.norday.core.exception.ConflictoException;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Categoria;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.CategoriaService;
import com.norday.core.service.TextosService;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.enfoque.model.EstadoAporte;
import com.norday.enfoque.model.EstadoSesion;
import com.norday.enfoque.model.ModoSesion;
import com.norday.enfoque.model.MotivosEnfoque;
import com.norday.enfoque.model.SesionEnfoque;
import com.norday.enfoque.model.dto.PeticionSesionDTO;
import com.norday.enfoque.model.dto.PeticionCategoriaDTO;
import com.norday.enfoque.model.dto.PeticionValoracionDTO;
import com.norday.enfoque.repository.ISesionEnfoqueDAO;
import com.norday.enfoque.service.PremioEnfoqueService.Premio;
import com.norday.gamificacion.model.DestinoDisponible;
import com.norday.gamificacion.model.ProgresoDestino;
import com.norday.gamificacion.model.ResultadoAporte;
import com.norday.gamificacion.service.DestinoMinutos;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Las sesiones de concentración de Norday Focus: guardarlas, pagar su premio,
 * llevar sus minutos a su destino y contarlas.
 *
 * <h2>Registrar una sesión: tres pasos, ninguna transacción grande</h2>
 *
 * {@link #registrar} no es {@code @Transactional} a propósito:
 * <ol>
 *   <li>Guarda la sesión en una transacción corta, idempotente por clave
 *       (INSERT … ON CONFLICT), y en la misma transacción paga el premio de
 *       la sesión (PremioEnfoqueService: monedas, XP y logros de Focus, con
 *       el usuario ya bloqueado). Si hay destino y la sesión cuenta, queda
 *       con el aporte PENDIENTE. Al confirmar, la sesión y su premio ya
 *       existen pase lo que pase después.</li>
 *   <li>Lleva los minutos al destino con {@link DestinoMinutos#aportar}, que
 *       corre en su propia transacción.</li>
 *   <li>Apunta el resultado en la sesión, en otra transacción corta.</li>
 * </ol>
 *
 * Por qué así y no todo junto: si el destino rechaza algo lanzando una
 * excepción dentro de una transacción compartida, esa transacción queda
 * marcada para deshacer y el commit de la sesión revienta con
 * UnexpectedRollbackException («if an inner transaction (of which the outer
 * caller is not aware) silently marks a transaction as rollback-only, the
 * outer caller still calls commit. The outer caller needs to receive an
 * UnexpectedRollbackException», documentación de Spring sobre propagación,
 * https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/tx-propagation.html).
 * Es la lección de asegurarIdentidad en el CLAUDE.md. Sin transacción
 * exterior, la sesión ya está confirmada cuando se aporta y ningún rechazo
 * puede llevársela por delante.
 *
 * Tampoco hace falta REQUIRES_NEW aquí: la misma página avisa de que la
 * transacción interior pide su propia conexión mientras la exterior retiene la
 * suya, y que con el pool justo eso puede acabar en un abrazo mortal. Sin
 * exterior, cada petición usa una sola conexión.
 *
 * Si el proceso muere entre el paso 2 y el 3, la sesión queda PENDIENTE y los
 * minutos ya están en el destino. El reintento con la misma clave lo completa:
 * el destino responde REPETIDO por la clave y no suma ni paga otra vez.
 *
 * Orden de bloqueo: sesión → destino. El paso 1 bloquea el alta de sesiones
 * del usuario y lo suelta al confirmar; el destino bloquea lo suyo en el paso
 * 2. Ninguna transacción tiene los dos a la vez, así que no pueden abrazarse.
 */
@Service
public class SesionEnfoqueService {

    /** El origen con el que llegan los minutos al destino. */
    public static final String ORIGEN = "ENFOQUE";

    public static final int OBJETIVO_MINIMO = 10;
    public static final int OBJETIVO_MAXIMO = 120;
    public static final int OBJETIVO_PASO = 5;
    /** Lo mínimo para que una sesión cuente: diez minutos. */
    public static final int DURACION_MINIMA_SEG = 10 * 60;
    /** La duración máxima (120 min) más un minuto de margen para el reloj. */
    public static final int DURACION_MAXIMA_SEG = OBJETIVO_MAXIMO * 60 + 60;

    /**
     * El tope del cronómetro (V50, D-122): su duración objetivo. A los 120
     * minutos se para solo, como cualquier sesión que llega a su objetivo.
     */
    public static final int TOPE_CRONOMETRO_MIN = OBJETIVO_MAXIMO;
    /** Cuánto puede adelantarse el reloj del móvil al del servidor. */
    public static final Duration MARGEN_FUTURO = Duration.ofMinutes(2);
    /** Lo más antigua que puede llegar una sesión (la cola sin conexión). */
    public static final Duration ANTIGUEDAD_MAXIMA = Duration.ofDays(7);
    public static final int DIAS_MAXIMOS_RESUMEN = 62;
    public static final int TAMANO_MAXIMO_PAGINA = 100;
    /** La última página del historial que se sirve. */
    public static final int PAGINA_MAXIMA = 10000;
    /** Lo que cabe en destino_tipo. */
    public static final int LONGITUD_MAXIMA_TIPO = 20;

    /** UUID en su forma canónica: UUID.fromString admite formas raras como "1-1-1-1-1". */
    private static final Pattern UUID_CANONICO =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SesionEnfoqueService.class);

    @Autowired
    private ISesionEnfoqueDAO sesionDAO;

    @Autowired
    private IUsuarioDAO usuarioDAO;

    /** Spring recolecta aquí los destinos de todos los dominios. */
    @Autowired
    private List<DestinoMinutos> destinos;

    @Autowired
    private ZonaUsuarioService zonaUsuarioService;

    @Autowired
    private TextosService textosService;

    @Autowired
    private RelojEnfoque reloj;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PremioEnfoqueService premioService;

    @Autowired
    private CategoriaService categoriaService;

    /** Una petición ya leída y con sus formatos validados. */
    public record Peticion(UUID clave, Instant inicio, int duracionSeg, int duracionObjetivoMin, EstadoSesion estado,
                           String destinoTipo, Long destinoId, Long categoriaId, ModoSesion modo) {}

    /**
     * Lo que pasó con los minutos de una sesión, para la respuesta.
     * {@code minutos} son los que están en el destino por esta sesión, y
     * monedas, XP y logros, lo que pagó el destino al recibirlos: en un
     * reintento, los guardados (el resultado original). El progreso del día
     * ({@code minutosDia}, {@code minutosObjetivo}, {@code diaHecho}) se lee
     * en el momento: en un reintento, cómo va ahora el día del destino.
     */
    public record Aporte(EstadoAporte estado, String motivo, int minutos, int monedas, int xp, Integer minutosDia,
                         Integer minutosObjetivo, Boolean diaHecho, List<String> logros) {}

    /**
     * El resultado de registrar: la sesión, su aporte (lo del destino), su
     * premio (lo de la sesión) y si se ha creado ahora (201) o ya existía
     * (200). En un reintento, el premio es el guardado.
     */
    public record Resultado(SesionEnfoque sesion, Aporte aporte, Premio premio, boolean nueva) {}

    public record DiaResumen(LocalDate dia, int minutos, int sesiones) {}

    /** Los minutos y las sesiones de una categoría en el rango del resumen (V50, D-122). */
    public record CategoriaResumen(Categoria categoria, int minutos, int sesiones) {}

    /**
     * {@code categorias}: las que tienen minutos en el rango, también las
     * archivadas, de más a menos minutos. {@code sinCategoriaMinutos} y
     * {@code sinCategoriaSesiones}: las sesiones sin categoría.
     */
    public record Resumen(List<DiaResumen> dias, int totalMinutos, int totalSesiones, int rachaActual,
                          List<CategoriaResumen> categorias, int sinCategoriaMinutos, int sinCategoriaSesiones) {}

    public record Pagina(List<SesionEnfoque> sesiones, int pagina, int tamano, long total, boolean hayMas) {}

    private record Alta(SesionEnfoque sesion, boolean nueva, Premio premio) {}

    // ── Destinos ─────────────────────────────────────────────────

    /** Los destinos a los que el usuario puede llevar minutos hoy, de todos los dominios. */
    public List<DestinoDisponible> destinos(Usuario usuario) {
        List<DestinoDisponible> todos = new ArrayList<>();
        for (DestinoMinutos destino : destinos) {
            todos.addAll(destino.disponibles((long) usuario.getUsuarioId()));
        }
        return todos;
    }

    // ── Registrar ────────────────────────────────────────────────

    public Resultado registrar(Usuario usuario, PeticionSesionDTO dto) {
        Peticion peticion = leer(dto, usuario);

        // Paso 1: la sesión, confirmada antes de tocar el destino.
        Alta alta = new TransactionTemplate(transactionManager).execute(estado -> guardar(usuario, peticion));
        SesionEnfoque sesion = alta.sesion();
        if (sesion.getAporteEstado() != EstadoAporte.PENDIENTE) {
            return new Resultado(sesion, aporteGuardado(sesion), alta.premio(), alta.nueva());
        }

        // Paso 2: el destino, en su propia transacción. Una excepción aquí es
        // técnica (el destino no lanza por sus reglas): sale como
        // DestinoNoDisponibleException (503) y la sesión queda PENDIENTE para
        // el reintento con la misma clave.
        ResultadoAporte resultado;
        try {
            resultado = aportar(sesion);
        } catch (RuntimeException e) {
            log.error("No se han podido llevar los minutos de la sesión {} a su destino", sesion.getId(), e);
            throw new DestinoNoDisponibleException(e);
        }

        // Paso 3: el resultado, en la sesión.
        EstadoAporte estado = EstadoAporte.valueOf(resultado.estado().name());
        int minutos = estado.minutosEnDestino() ? sesion.minutos() : 0;
        sesionDAO.guardarAporte(sesion.getId(), estado, resultado.motivo(), minutos, resultado.monedas(),
                resultado.xp(), SesionEnfoque.textoDeLogros(resultado.logros()));
        SesionEnfoque guardada = sesionDAO.releer(sesion.getId());
        // Si otro reintento simultáneo apuntó antes otro resultado, manda el
        // guardado: la respuesta no puede contradecir a la base de datos.
        Aporte aporte = guardada.getAporteEstado() == estado
                ? new Aporte(estado, resultado.motivo(), guardada.getMinutosAportados(), resultado.monedas(),
                        resultado.xp(), resultado.minutosDia(), resultado.minutosObjetivo(), resultado.diaHecho(),
                        resultado.logros())
                : aporteGuardado(guardada);
        return new Resultado(guardada, aporte, alta.premio(), alta.nueva());
    }

    /**
     * Paso 1, dentro de su transacción. Con la clave ya usada devuelve la
     * sesión guardada si el cuerpo es el mismo, y 409 si no. Las reglas de
     * tiempo y el solape solo se miran al crearla: un reintento puede llegar
     * días después.
     */
    private Alta guardar(Usuario usuario, Peticion peticion) {
        // Las altas de sesiones del usuario, de una en una, para que dos no
        // pasen a la vez la comprobación de solape: el bloqueo del usuario del
        // motor (FOR NO KEY UPDATE, con su tope de espera), el mismo que
        // completar y todo lo que le da monedas o logros. Si la cuenta se ha
        // borrado mientras se esperaba, 404: no es un fallo para reintentar.
        if (!usuarioDAO.bloquear(usuario.getUsuarioId())) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
        SesionEnfoque existente = sesionDAO.findByClave(peticion.clave());
        if (existente != null) {
            return yaGuardada(laMisma(existente, usuario, peticion));
        }

        validarTiempo(peticion, usuario);
        LocalDateTime inicio = LocalDateTime.ofInstant(peticion.inicio(), ZoneOffset.UTC);
        LocalDateTime fin = inicio.plusSeconds(peticion.duracionSeg());
        if (sesionDAO.haySolape(usuario.getUsuarioId(), inicio, fin)) {
            throw new ConflictoException(textosService.texto("enfoque.sesion.solape", usuario));
        }

        SesionEnfoque sesion = new SesionEnfoque();
        sesion.setUsuario(usuario);
        sesion.setClave(peticion.clave());
        sesion.setInicioUtc(inicio);
        sesion.setDuracionSeg(peticion.duracionSeg());
        sesion.setDuracionObjetivoMin(peticion.duracionObjetivoMin());
        sesion.setEstado(peticion.estado());
        sesion.setDia(diaDe(peticion.inicio(), usuario));
        sesion.setDestinoTipo(peticion.destinoTipo());
        sesion.setDestinoRef(peticion.destinoId());
        sesion.setModo(peticion.modo());
        sesion.setCategoria(categoriaDe(usuario, peticion));
        sesion.setCreadoEn(LocalDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        if (peticion.destinoTipo() == null) {
            sesion.setAporteEstado(EstadoAporte.SIN_DESTINO);
        } else if (!peticion.estado().cuenta()) {
            sesion.setAporteEstado(EstadoAporte.RECHAZADO);
            sesion.setAporteMotivo(MotivosEnfoque.SESION_PERDIDA);
        } else {
            sesion.setAporteEstado(EstadoAporte.PENDIENTE);
        }
        sesion.setMinutosAportados(0);
        sesion.setMonedasAportadas(0);
        sesion.setXpAportada(0);
        sesion.setLogrosAportados(null);

        Integer id = sesionDAO.insertarSiClaveLibre(sesion);
        if (id == null) {
            // La clave la ha guardado otra cuenta entretanto (el bloqueo es
            // por usuario): no es esta sesión.
            return yaGuardada(laMisma(sesionDAO.findByClave(peticion.clave()), usuario, peticion));
        }
        SesionEnfoque nueva = sesionDAO.findById(id);
        // El premio de la sesión, aquí: dentro de la transacción del alta y con
        // el usuario bloqueado desde el principio. Si falla, no queda nada y
        // el reintento lo hace entero.
        Premio premio = premioService.pagar(usuario, nueva);
        return new Alta(nueva, true, premio);
    }

    /** Una sesión que ya estaba guardada: su premio es el guardado, sin pagar otra vez. */
    private Alta yaGuardada(SesionEnfoque guardada) {
        return new Alta(guardada, false, PremioEnfoqueService.guardado(guardada));
    }

    /** La sesión guardada con esa clave, si es la misma petición; si no, 409. */
    private SesionEnfoque laMisma(SesionEnfoque guardada, Usuario usuario, Peticion peticion) {
        boolean misma = guardada != null
                && guardada.getUsuario().getUsuarioId() == usuario.getUsuarioId()
                && guardada.getInicioUtc().equals(LocalDateTime.ofInstant(peticion.inicio(), ZoneOffset.UTC))
                && guardada.getDuracionSeg() == peticion.duracionSeg()
                && guardada.getDuracionObjetivoMin() == peticion.duracionObjetivoMin()
                && guardada.getEstado() == peticion.estado()
                && Objects.equals(guardada.getDestinoTipo(), peticion.destinoTipo())
                && Objects.equals(guardada.getDestinoRef(), peticion.destinoId())
                && guardada.getModo() == peticion.modo()
                && laMismaCategoria(guardada, usuario, peticion);
        if (!misma) {
            throw new ConflictoException(textosService.texto("enfoque.sesion.clave.otra", usuario));
        }
        return guardada;
    }

    /**
     * La categoría con la que se guarda la sesión (D-122). Con un hábito, la
     * que tiene el hábito ahora (el destino lo dice; null si no tiene). Sin
     * destino, la pedida si el usuario la puede poner (una global o una suya
     * sin archivar); si no, ninguna, como un destino que no vale: nunca se
     * pierde una sesión por eso.
     */
    private Categoria categoriaDe(Usuario usuario, Peticion peticion) {
        if (peticion.destinoTipo() != null) {
            DestinoMinutos destino = destinoDe(peticion.destinoTipo());
            Integer id = destino == null ? null
                    : destino.categoriaDe((long) usuario.getUsuarioId(), peticion.destinoId());
            return id == null ? null : categoriaService.buscarPorId(id);
        }
        return categoriaService.paraUsuario(usuario, peticion.categoriaId());
    }

    /**
     * ¿Pidió la misma categoría? Con un destino no la pide (la pone el
     * hábito): la misma. Sin destino, con la misma, sí; con otra, no (409).
     * Si se guardó sin categoría porque la pedida no valía (ajena o
     * archivada), el reintento con esa misma es la misma petición: sigue sin
     * valer, y la sesión no debe chocar por eso. Una categoría que se archiva
     * después del alta la sigue llevando la sesión, así que la comparación
     * por id basta.
     */
    private boolean laMismaCategoria(SesionEnfoque guardada, Usuario usuario, Peticion peticion) {
        if (peticion.destinoTipo() != null) {
            return true;
        }
        Categoria categoria = guardada.getCategoria();
        Long guardadaId = categoria == null ? null : (long) categoria.getCategoriaId();
        if (Objects.equals(guardadaId, peticion.categoriaId())) {
            return true;
        }
        return guardadaId == null && categoriaService.paraUsuario(usuario, peticion.categoriaId()) == null;
    }

    /** El destino que declara ese tipo; null si ninguno. */
    private DestinoMinutos destinoDe(String tipo) {
        return destinos.stream().filter(d -> d.tipo().equals(tipo)).findFirst().orElse(null);
    }

    /** Paso 2: el destino del tipo de la sesión; un tipo que nadie declara, RECHAZADO. */
    private ResultadoAporte aportar(SesionEnfoque sesion) {
        DestinoMinutos destino = destinoDe(sesion.getDestinoTipo());
        if (destino == null) {
            return ResultadoAporte.rechazado(MotivosEnfoque.DESTINO_DESCONOCIDO);
        }
        return destino.aportar((long) sesion.getUsuario().getUsuarioId(), sesion.getDestinoRef(), sesion.minutos(),
                sesion.getClave(), sesion.getDia(), ORIGEN);
    }

    /**
     * El aporte tal como está guardado (lo que pagó el destino la primera
     * vez), con el progreso del día leído ahora del destino si los minutos
     * están allí. Solo lee: no vuelve a aportar, porque el registro podría
     * haberse deshecho y se sumaría otra vez.
     */
    private Aporte aporteGuardado(SesionEnfoque sesion) {
        ProgresoDestino progreso = null;
        if (sesion.getAporteEstado().minutosEnDestino()) {
            DestinoMinutos destino = destinoDe(sesion.getDestinoTipo());
            if (destino != null) {
                progreso = destino.progreso((long) sesion.getUsuario().getUsuarioId(), sesion.getDestinoRef(),
                        sesion.getDia());
            }
        }
        return new Aporte(sesion.getAporteEstado(), sesion.getAporteMotivo(), sesion.getMinutosAportados(),
                sesion.getMonedasAportadas(), sesion.getXpAportada(),
                progreso != null ? progreso.minutosDia() : null,
                progreso != null ? progreso.minutosObjetivo() : null,
                progreso != null ? progreso.diaHecho() : null,
                sesion.logros());
    }

    /** El día de inicio en la zona del usuario: el día al que van los minutos. */
    private LocalDate diaDe(Instant inicio, Usuario usuario) {
        return inicio.atZone(zonaUsuarioService.zonaDe(usuario)).toLocalDate();
    }

    // ── Validación ───────────────────────────────────────────────

    /** Formatos y rangos que no dependen del reloj. Cualquier fallo, 400 con texto traducido. */
    Peticion leer(PeticionSesionDTO dto, Usuario usuario) {
        if (dto == null || dto.clave() == null || !UUID_CANONICO.matcher(dto.clave().trim()).matches()) {
            throw invalida("enfoque.peticion.clave", usuario);
        }
        UUID clave = UUID.fromString(dto.clave().trim());

        Instant inicio;
        try {
            inicio = dto.inicioUtc() == null ? null : Instant.parse(dto.inicioUtc().trim());
        } catch (DateTimeParseException e) {
            inicio = null;
        }
        if (inicio == null) {
            throw invalida("enfoque.peticion.inicio", usuario);
        }
        // Postgres guarda microsegundos: así el reintento compara igual.
        inicio = inicio.truncatedTo(ChronoUnit.MICROS);

        ModoSesion modo = ModoSesion.CUENTA_ATRAS;
        if (dto.modo() != null) {
            try {
                modo = ModoSesion.valueOf(dto.modo().trim());
            } catch (IllegalArgumentException e) {
                throw invalida("enfoque.peticion.modo", usuario);
            }
        }

        EstadoSesion estado = null;
        if (dto.estado() != null) {
            try {
                estado = EstadoSesion.valueOf(dto.estado().trim());
            } catch (IllegalArgumentException e) {
                estado = null;
            }
        }
        if (estado == null) {
            throw invalida("enfoque.peticion.estado", usuario);
        }

        // El cronómetro no elige duración: su objetivo es el tope. Pararlo con
        // más de diez minutos es completarlo (D-122): una TERMINADA pasa a
        // COMPLETADA, y así el reintento compara igual.
        Integer objetivo = dto.duracionObjetivoMin();
        if (modo == ModoSesion.CRONOMETRO) {
            if (objetivo != null && objetivo != TOPE_CRONOMETRO_MIN) {
                throw invalida("enfoque.peticion.objetivo.cronometro", usuario, TOPE_CRONOMETRO_MIN);
            }
            objetivo = TOPE_CRONOMETRO_MIN;
            if (estado == EstadoSesion.TERMINADA) {
                estado = EstadoSesion.COMPLETADA;
            }
        }
        if (objetivo == null || objetivo < OBJETIVO_MINIMO || objetivo > OBJETIVO_MAXIMO
                || objetivo % OBJETIVO_PASO != 0) {
            throw invalida("enfoque.peticion.objetivo", usuario, OBJETIVO_MINIMO, OBJETIVO_MAXIMO, OBJETIVO_PASO);
        }

        Integer duracion = dto.duracionSeg();
        if (duracion == null || duracion < 0) {
            throw invalida("enfoque.peticion.duracion", usuario);
        }
        if (duracion > DURACION_MAXIMA_SEG) {
            throw invalida("enfoque.peticion.duracion.maxima", usuario, OBJETIVO_MAXIMO);
        }
        if (estado.cuenta() && duracion < DURACION_MINIMA_SEG) {
            throw invalida("enfoque.peticion.duracion.minima", usuario, DURACION_MINIMA_SEG / 60);
        }
        // Sin pausas, una sesión no puede durar más que lo elegido; el minuto
        // de margen es para el reloj, como en la duración máxima.
        if (duracion > objetivo * 60 + 60) {
            throw invalida("enfoque.peticion.duracion.objetivo", usuario, objetivo);
        }

        String destinoTipo = null;
        Long destinoId = null;
        if (dto.destino() != null) {
            String tipo = dto.destino().tipo() == null ? "" : dto.destino().tipo().trim();
            Long id = dto.destino().id();
            if (tipo.isEmpty() || tipo.length() > LONGITUD_MAXIMA_TIPO || id == null || id <= 0) {
                throw invalida("enfoque.peticion.destino", usuario);
            }
            destinoTipo = tipo;
            destinoId = id;
        }
        // Un hábito o una categoría, nunca los dos (la misma línea «Para:» de la
        // app): con un hábito, la sesión toma la categoría del hábito.
        if (destinoTipo != null && dto.categoria() != null) {
            throw invalida("enfoque.peticion.destino.categoria", usuario);
        }
        return new Peticion(clave, inicio, duracion, objetivo, estado, destinoTipo, destinoId, dto.categoria(), modo);
    }

    /** Las reglas de tiempo de una sesión nueva, contra el reloj del servidor. */
    private void validarTiempo(Peticion peticion, Usuario usuario) {
        Instant ahora = reloj.ahora();
        Instant fin = peticion.inicio().plusSeconds(peticion.duracionSeg());
        if (fin.isAfter(ahora.plus(MARGEN_FUTURO))) {
            throw invalida("enfoque.peticion.futura", usuario);
        }
        if (peticion.inicio().isBefore(ahora.minus(ANTIGUEDAD_MAXIMA))) {
            throw invalida("enfoque.peticion.antigua", usuario, ANTIGUEDAD_MAXIMA.toDays());
        }
    }

    private SesionInvalidaException invalida(String clave, Usuario usuario, Object... args) {
        return new SesionInvalidaException(textosService.texto(clave, usuario, args));
    }

    // ── Valoración (V50, D-122) ──────────────────────────────────

    /** Lo más largo de una nota: lo mismo que en Norday Habits. */
    public static final int NOTA_MAXIMA = SesionEnfoque.LONGITUD_NOTA;

    /**
     * Guarda cómo fue una sesión del usuario: valoración de 1 a 5 y nota de
     * hasta 500 caracteres, las dos opcionales; sustituye lo que hubiera (un
     * null lo quita). Una nota vacía o de solo espacios es null. 404 si la
     * sesión no existe o no es suya; 400 si no cumple. No paga ni concede
     * nada.
     */
    public SesionEnfoque valorar(Usuario usuario, String claveTexto, PeticionValoracionDTO peticion) {
        SesionEnfoque sesion = sesionDelUsuario(usuario, claveTexto);
        Integer valoracion = peticion == null ? null : peticion.valoracion();
        if (valoracion != null && (valoracion < 1 || valoracion > 5)) {
            throw invalida("enfoque.valoracion.rango", usuario);
        }
        String nota = peticion == null || peticion.nota() == null ? null : peticion.nota().trim();
        if (nota != null && nota.isEmpty()) {
            nota = null;
        }
        if (nota != null && nota.codePointCount(0, nota.length()) > NOTA_MAXIMA) {
            throw invalida("enfoque.valoracion.nota", usuario, NOTA_MAXIMA);
        }
        sesionDAO.guardarValoracion(sesion.getId(), valoracion, nota);
        return sesionDAO.releer(sesion.getId());
    }

    // ── Cambiar la categoría (D-125, F15) ────────────────────────

    /**
     * Cambia la categoría de una sesión del usuario que no fue a un hábito.
     * {@code categoriaId} null la deja sin categoría; si no, tiene que ser
     * una que el usuario pueda poner ahora (global, o suya sin archivar:
     * {@link CategoriaService#paraUsuario}). 404 si la sesión no existe o no
     * es suya; 409 si fue a un hábito (su categoría es la del hábito); 400 sin
     * cuerpo o con una categoría que no vale. No paga ni concede nada: la
     * categoría solo cuenta para el resumen.
     */
    public SesionEnfoque cambiarCategoria(Usuario usuario, String claveTexto, PeticionCategoriaDTO peticion) {
        SesionEnfoque sesion = sesionDelUsuario(usuario, claveTexto);
        if (sesion.getDestinoTipo() != null) {
            throw new ConflictoException(textosService.texto("enfoque.categoria.con.habito", usuario));
        }
        if (peticion == null) {
            throw invalida("enfoque.peticion.mal_formada", usuario);
        }
        Integer categoriaId = null;
        if (peticion.categoriaId() != null) {
            Categoria categoria = categoriaService.paraUsuario(usuario, peticion.categoriaId());
            if (categoria == null) {
                throw invalida("enfoque.categoria.no.vale", usuario);
            }
            categoriaId = categoria.getCategoriaId();
        }
        sesionDAO.guardarCategoria(sesion.getId(), categoriaId);
        return sesionDAO.releer(sesion.getId());
    }

    /** La sesión del usuario con esa clave; 404 si no existe, no es suya o la clave no es un UUID. */
    private SesionEnfoque sesionDelUsuario(Usuario usuario, String claveTexto) {
        UUID clave = claveTexto == null || !UUID_CANONICO.matcher(claveTexto.trim()).matches()
                ? null : UUID.fromString(claveTexto.trim());
        SesionEnfoque sesion = clave == null ? null : sesionDAO.findByClave(clave);
        if (sesion == null || sesion.getUsuario().getUsuarioId() != usuario.getUsuarioId()) {
            throw new RecursoNoEncontradoException(textosService.texto("enfoque.sesion.no.encontrada", usuario));
        }
        return sesion;
    }

    // ── Resumen e historial ──────────────────────────────────────

    /**
     * Minutos y sesiones por día entre dos fechas (como mucho 62 días), sus
     * totales y la racha de enfoque. Todo cuenta solo COMPLETADA y TERMINADA.
     * Salen todos los días del rango, también los que no tienen sesiones.
     */
    public Resumen resumen(Usuario usuario, String desdeTexto, String hastaTexto) {
        LocalDate desde;
        LocalDate hasta;
        try {
            desde = LocalDate.parse(desdeTexto);
            hasta = LocalDate.parse(hastaTexto);
        } catch (DateTimeParseException | NullPointerException e) {
            throw invalida("enfoque.resumen.fechas", usuario);
        }
        if (hasta.isBefore(desde) || ChronoUnit.DAYS.between(desde, hasta) + 1 > DIAS_MAXIMOS_RESUMEN) {
            throw invalida("enfoque.resumen.rango", usuario, DIAS_MAXIMOS_RESUMEN);
        }

        Map<LocalDate, int[]> porDia = new LinkedHashMap<>();
        for (LocalDate dia = desde; !dia.isAfter(hasta); dia = dia.plusDays(1)) {
            porDia.put(dia, new int[2]);
        }
        int totalMinutos = 0;
        int totalSesiones = 0;
        Map<Integer, Categoria> categorias = new LinkedHashMap<>();
        Map<Integer, int[]> porCategoria = new LinkedHashMap<>();
        int[] sinCategoria = new int[2];
        for (SesionEnfoque sesion : sesionDAO.findByUsuarioEntre(usuario.getUsuarioId(), desde, hasta)) {
            if (!sesion.getEstado().cuenta()) continue;
            int[] cuenta = porDia.get(sesion.getDia());
            if (cuenta == null) continue;
            cuenta[0] += sesion.minutos();
            cuenta[1]++;
            totalMinutos += sesion.minutos();
            totalSesiones++;
            Categoria categoria = sesion.getCategoria();
            int[] deLaCategoria = sinCategoria;
            if (categoria != null) {
                categorias.putIfAbsent(categoria.getCategoriaId(), categoria);
                deLaCategoria = porCategoria.computeIfAbsent(categoria.getCategoriaId(), id -> new int[2]);
            }
            deLaCategoria[0] += sesion.minutos();
            deLaCategoria[1]++;
        }
        List<DiaResumen> dias = new ArrayList<>();
        porDia.forEach((dia, cuenta) -> dias.add(new DiaResumen(dia, cuenta[0], cuenta[1])));
        List<CategoriaResumen> resumenCategorias = new ArrayList<>();
        porCategoria.forEach((id, cuenta) ->
                resumenCategorias.add(new CategoriaResumen(categorias.get(id), cuenta[0], cuenta[1])));
        // De más a menos minutos; a igualdad, por id, para que el orden no baile.
        resumenCategorias.sort(java.util.Comparator.comparingInt(CategoriaResumen::minutos).reversed()
                .thenComparingInt(c -> c.categoria().getCategoriaId()));
        return new Resumen(dias, totalMinutos, totalSesiones, rachaActual(usuario), resumenCategorias,
                sinCategoria[0], sinCategoria[1]);
    }

    /**
     * Días seguidos con al menos una sesión que cuenta, terminando hoy o ayer
     * (en la zona del usuario): hoy todavía no ha acabado, así que no tener
     * sesión hoy no rompe la racha de ayer.
     */
    int rachaActual(Usuario usuario) {
        ZoneId zona = zonaUsuarioService.zonaDe(usuario);
        LocalDate hoy = LocalDate.ofInstant(reloj.ahora(), zona);
        List<LocalDate> dias = sesionDAO.diasQueCuentanHasta(usuario.getUsuarioId(), hoy);
        if (dias.isEmpty()) return 0;
        LocalDate esperado = dias.get(0);
        if (!esperado.equals(hoy) && !esperado.equals(hoy.minusDays(1))) return 0;
        int racha = 0;
        for (LocalDate dia : dias) {
            if (!dia.equals(esperado)) break;
            racha++;
            esperado = esperado.minusDays(1);
        }
        return racha;
    }

    /** Una página del historial, de la más reciente a la más antigua. */
    public Pagina historial(Usuario usuario, int pagina, int tamano) {
        return historial(usuario, pagina, tamano, null);
    }

    /**
     * Una página del historial, sin las perdidas (no suman nada; Quim,
     * 18-dic). {@code categoria}: null, todas; 0, las que no llevan; otra, las
     * de esa categoría (de otro usuario o que no existe: ninguna). Negativa,
     * 400.
     */
    public Pagina historial(Usuario usuario, int pagina, int tamano, Integer categoria) {
        if (pagina < 0 || pagina > PAGINA_MAXIMA || tamano < 1 || tamano > TAMANO_MAXIMO_PAGINA) {
            throw invalida("enfoque.historial.pagina", usuario, PAGINA_MAXIMA, TAMANO_MAXIMO_PAGINA);
        }
        if (categoria != null && categoria < 0) {
            throw invalida("enfoque.peticion.mal_formada", usuario);
        }
        List<SesionEnfoque> sesiones = sesionDAO.pagina(usuario.getUsuarioId(), pagina, tamano, categoria);
        long total = sesionDAO.contar(usuario.getUsuarioId(), categoria);
        return new Pagina(sesiones, pagina, tamano, total, ((long) pagina + 1) * tamano < total);
    }

    /** Lo que ofrece el filtro del historial: las categorías con sesiones y si hay alguna sin. */
    public record FiltrosHistorial(List<Categoria> categorias, boolean conSinCategoria) {}

    /**
     * Las categorías que llevan las sesiones del historial (sin perdidas), por
     * nombre, y si alguna no lleva: lo que ofrece el filtro (Quim, 18-dic).
     */
    public FiltrosHistorial filtrosHistorial(Usuario usuario) {
        List<Categoria> categorias = new ArrayList<>(sesionDAO.categoriasDelHistorial(usuario.getUsuarioId()));
        categorias.sort(java.util.Comparator.comparing(Categoria::getNombre, String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(Categoria::getCategoriaId));
        return new FiltrosHistorial(categorias, sesionDAO.hayHistorialSinCategoria(usuario.getUsuarioId()));
    }
}
