package com.norday.gamificacion.config;

import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.model.Oferta;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.repository.IOfertaDAO;
import com.norday.gamificacion.repository.IProductoDAO;
import com.norday.gamificacion.service.RelojTienda;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Siembra el catálogo genérico de gamificación: los logros que no dependen
 * de ningún dominio (cuenta, perfil, reseña) y la tienda de productos.
 *
 * Los logros se comprueban por código, fila a fila: el catálogo de logros
 * lo siembran dos módulos distintos, y una guarda todo-o-nada sobre la
 * tabla entera haría que el segundo en arrancar no sembrara nada.
 *
 * Reactivar algo retirado. Una entrada que sale de LOGROS o PRODUCTOS se
 * pone activo=false en el siguiente arranque, pero sólo si ya existía en
 * la BD. Al volver a descomentarla:
 * - Si no existe en la BD, basta con descomentar: se crea en el siguiente
 *   arranque. A 24-sep-2026 es el caso de todo lo comentado aquí, en
 *   producción y en staging: las BD se reiniciaron después de retirarlo.
 * - Si existe con activo=false, descomentar NO basta: findByCodigo!=null
 *   salta la creación. Hace falta una migración nueva con un UPDATE. Nunca
 *   editar una migración ya aplicada: Flyway rechaza el cambio de checksum.
 * Antes de reactivar, comprobarlo con un SELECT en cada BD.
 */
@Component
public class CatalogoGamificacionInitializer implements CommandLineRunner {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(CatalogoGamificacionInitializer.class);

    @Autowired
    private ILogroDAO logroDAO;

    @Autowired
    private IProductoDAO productoDAO;

    @Autowired
    private IOfertaDAO ofertaDAO;

    @Autowired
    private RelojTienda reloj;

    // {codigo, nombre, descripcion, categoria, nivel, puntos}
    private static final String[][] LOGROS = {
            // Inicio
            {"BIENVENIDO", "Bienvenido/a", "Personaliza tu perfil de usuario", "Inicio", "Facil", "50"},
            {"LOGIN_GOOGLE", "Conectado con Google", "Inicia sesión usando tu cuenta de Google", "Inicio", "Facil", "50"},
            // Exploración
            // INTERACCION_RESENA desactivado el 24-ago-2026: incentivar la interacción
            // con el diálogo de reseña de Play va contra la política de Google (ver
            // migración V7). El diálogo de reseña se sigue mostrando en la app, solo se
            // retira la recompensa.
            // {"INTERACCION_RESENA", "Tu opinión cuenta", "Interactúa con la valoración de la app en Google Play", "Exploración", "Facil", "100"},
            // Identidad
            // Uno por tema, otorgado al conseguirlo por cualquiera de las tres
            // vías (compra, regalo, elección gratuita del onboarding). El premio
            // (250) es estrictamente menor que el precio de un tema (1250): si
            // se igualaran, comprar temas fabricaría puntos.
            {"IDENTIDAD_PROFUNDIDAD", "Bajo las estrellas", "Consigue la identidad Profundidad", "Identidad", "Facil", "250"},
            {"IDENTIDAD_NEOTOKYO_PLUS", "Luces de neón", "Consigue la identidad Neotokyo+", "Identidad", "Facil", "250"},
            // IDENTIDAD_ALBA retirado el 17-sep-2026: su producto TEMA_ALBA está
            // comentado desde el 6-sep, así que el logro era inalcanzable. Para
            // reactivarlo, ver «Reactivar algo retirado» en la cabecera de la clase.
            // {"IDENTIDAD_ALBA", "Primera luz", "Consigue la identidad Alba", "Identidad", "Facil", "250"},
            {"IDENTIDAD_DULCE", "Con cariño", "Consigue la identidad Dulce", "Identidad", "Facil", "250"},
            // Mascota. Se otorgan en MascotaService.ganarExperiencia al cambiar
            // de fase. Los códigos se comparan literalmente allí: renombrarlos
            // aquí los deja inalcanzables sin que nada falle.
            {"MASCOTA_CRIA", "Ha salido del cascarón", "Tu mascota evoluciona de huevo a cría", "Mascota", "Medio", "100"},
            {"MASCOTA_ADULTO", "Nori ha crecido", "Tu mascota evoluciona de cría a adulto", "Mascota", "Medio", "100"},
            // El recetario de Nori (T-108a). Se otorgan en ProductoService al
            // comer; los códigos se comparan literalmente allí.
            {"RECETARIO_3", "Paladar curioso", "Prueba 3 comidas distintas", "Mascota", "Facil", "50"},
            {"RECETARIO_COMPLETO", "Recetario completo", "Prueba todas las comidas de Nori", "Mascota", "Medio", "100"},
    };

    // {codigo, nombre, descripcion, categoria, tipo, precio}
    // Se comprueba producto a producto por su código: añadir una fila nueva
    // aquí la crea en el próximo arranque aunque la tabla ya tenga datos.
    private static final String[][] PRODUCTOS = {
            // ESCUDO_RACHA desactivado el 24-ago-2026: se vendía sin estar
            // implementado. La migración V6 lo puso activo=false en la BD de
            // entonces. Para reactivarlo, ver «Reactivar algo retirado» en la
            // cabecera de la clase.
            // {"ESCUDO_RACHA", "Escudo de racha", "Protege tu racha durante 1 día si olvidas completar tu hábito", "Protección", "CONSUMIBLE", "300"},
            // Las cuatro identidades. Sustituyen a las siete paletas antiguas, que
            // sólo se diferenciaban en color; éstas cambian además letra, forma y
            // radio. El código tiene que coincidir letra por letra con las claves de
            // `catalogoIdentidades` (norday_flutter_core, theme/identidades_paleta.dart)
            // o el cliente no sabe qué identidad aplicar al equipar.
            //
            // Mismo precio las cuatro y ninguna gratis aquí: que el usuario nuevo se
            // lleve una sin pagar es un mecanismo de onboarding aparte, no del
            // catálogo. Precios del rebalanceo del 24-nov-2026 (D-71,
            // docs/decisiones/2026-11-24-precios-tienda.md). Cambiar el precio de una
            // fila que ya existe exige migración además de este array.
            {"TEMA_PROFUNDIDAD", "Profundidad", "Un viaje espacial entre constelaciones, estrellas fugaces y cohetes", "Tema", "EQUIPABLE", "1250"},
            {"TEMA_NEOTOKYO_PLUS", "Neotokyo+", "Neón sobre negro, ángulos cortados y letra técnica", "Tema", "EQUIPABLE", "1250"},
            // TEMA_ALBA desactivado el 6-sep-2026: se sale a Google Play con tres
            // identidades y su rebranding queda aplazado. Para reactivarlo, ver
            // «Reactivar algo retirado» en la cabecera de la clase.
            // {"TEMA_ALBA", "Alba", "Luz de papel, salvia y terracota, sin cajas ni ruido", "Tema", "EQUIPABLE", "1000"},
            {"TEMA_DULCE", "Dulce", "Rosa suave, formas de píldora y un guiño manuscrito", "Tema", "EQUIPABLE", "1250"},
            // Los diez avatares, desactivados el 15-sep-2026: no encajaban con
            // nada de la app y salen de la primera versión. Al salir de este
            // array, inicializarProductos() los pone activo=false en el próximo
            // arranque, y el catálogo deja de servirlos — con eso la categoría
            // Avatar desaparece sola de Tienda y de Colección.
            //
            // El esqueleto se conserva entero: catalogoAvatares, AvatarUsuario,
            // SelectorAvatarGratis y los PNG siguen en norday_flutter_core.
            //
            // Para reactivarlos, ver «Reactivar algo retirado» en la cabecera de
            // la clase.
            //
            // placeholder hasta que revises los DiceBear reales
            // {"AVATAR_ZORRO", "Zorro", "Avatar ilustrado de zorro", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_GATO", "Gato", "Avatar ilustrado de gato", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_BUHO", "Búho", "Avatar ilustrado de búho", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_PANDA", "Panda", "Avatar ilustrado de panda", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_TORTUGA", "Tortuga", "Avatar ilustrado de tortuga", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_PERRO", "Perro", "Avatar ilustrado de perro", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_CONEJO", "Conejo", "Avatar ilustrado de conejo", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_KOALA", "Koala", "Avatar ilustrado de koala", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_PINGUINO", "Pingüino", "Avatar ilustrado de pingüino", "Avatar", "EQUIPABLE", "500"},
            // {"AVATAR_LEON", "León", "Avatar ilustrado de león", "Avatar", "EQUIPABLE", "500"},
            // placeholder: falta imagen/icono real. Precio del rebalanceo del 24-nov-2026.
            // Sigue siendo la comida de bienvenida; solo cambia el nombre (V37).
            {"COMIDA_BASICA", "Bayas del bosque", "Bayas del bosque para Nori: alimentan y dan experiencia", "Consumible", "CONSUMIBLE", "100"},
    };

    /**
     * Una comida de Nori (T-078). Con [hasta] y [coleccion] es de temporada:
     * se vende solo con su oferta, a [precio]. Sin ellos se vende siempre.
     */
    private record Comida(String codigo, String nombre, String descripcion, int precio,
                          String coleccion, LocalDate hasta) {}

    /** El core que sabe pintar las cinco comidas nuevas. */
    static final String VERSION_CORE_COMIDAS = "0.65.0";

    // Las cinco comidas que acompañan a COMIDA_BASICA. Los códigos tienen que
    // coincidir con los del core. Todas dan lo mismo al comerlas (usarProducto).
    static final List<Comida> COMIDAS = List.of(
            new Comida("COMIDA_AGUA_FRESCA", "Agua fresca",
                    "Agua fresca para Nori: alimenta y da experiencia", 50, null, null),
            new Comida("COMIDA_CHOCOLATE", "Chocolate caliente",
                    "Chocolate caliente para Nori: alimenta y da experiencia", 150,
                    "INVIERNO_2026", LocalDate.of(2027, 2, 28)),
            new Comida("COMIDA_TURRON", "Turrón",
                    "Turrón para Nori: alimenta y da experiencia", 150,
                    "NAVIDAD_2026", LocalDate.of(2027, 1, 7)),
            new Comida("COMIDA_AGUA_GAS", "Agua con gas",
                    "Agua con gas para Nori: alimenta y da experiencia", 200, null, null),
            new Comida("COMIDA_MIEL", "Miel de flor",
                    "Miel de flor para Nori: alimenta y da experiencia", 250, null, null)
    );

    /**
     * Un fondo de la casa de Nori (T-067a): una pieza del cuarto que se pinta
     * detrás de Nori. Es un equipable cuya categoría es su casilla (como
     * "Cabeza" o "Cuerpo") y se vende siempre a [precio], sin oferta.
     *
     * Hoy no hay ninguno (T-111d, 2-dic-2026): el cielo lo pone la hora del
     * día, y FONDO_ATARDECER y FONDO_LLUVIA se retiraron. Techo, pared y suelo
     * NO van como fondos sino como objetos de OBJETOS, cada uno con su casilla.
     * FONDOS sigue vacía. El esqueleto se conserva; hoy inicializarFondos
     * siempre pone "Fondo".
     */
    private record Fondo(String codigo, String nombre, String descripcion, int precio) {}

    /** El core que sabe pintar los fondos: el mismo que las comidas, la versión grande. */
    static final String VERSION_CORE_CASA = "0.65.0";

    // Vacía a propósito (T-111d). Los códigos tienen que coincidir con los del core.
    static final List<Fondo> FONDOS = List.of();

    /**
     * Una prenda de Nori (Nori vestida, N-13): genérica, para todas las apps.
     * El sitio es la categoría (una equipada por sitio, V29). Se vende con
     * una sola oferta, a [precio], desde el día del alta hasta [hasta].
     */
    private record Prenda(String codigo, String nombre, String descripcion, String sitio,
                          String coleccion, int precio, LocalDate hasta) {}

    /**
     * El core que sabe pintarlas (V30, T-024): una APK con un core anterior no
     * las ve en el catálogo ni las puede comprar.
     */
    static final String VERSION_CORE_PRENDAS = "0.56.0";

    // La primera temporada (decisiones 17 a 21 de Nori vestida y D-31,
    // 18-nov-2026): Navidad e Invierno a la venta desde el día de salida.
    // El gorro de Papá Noel es el regalo de toda la Navidad (D-29, D-30).
    // Los códigos tienen que coincidir con los del core (CatalogosCore) y con
    // el manifiesto del arte; las colecciones, con CatalogosCore.coleccion.
    // Una prenda no se retira al acabar su temporada: deja de venderse porque
    // su oferta caduca, y sigue siendo de quien la tiene.
    static final List<Prenda> PRENDAS = List.of(
            new Prenda("PRENDA_GORRO_LANA", "Gorro de lana",
                    "Para las mañanas frías. El brote sigue asomando.",
                    "Cabeza", "INVIERNO_2026", 400, LocalDate.of(2027, 2, 28)),
            new Prenda("PRENDA_BUFANDA", "Bufanda de rayas",
                    "Calentita, a rayas y con flecos.",
                    "Cuerpo", "INVIERNO_2026", 400, LocalDate.of(2027, 2, 28)),
            new Prenda("PRENDA_GORRO_NOEL", "Gorro de Papá Noel",
                    "Con borla. Tapa el brote.",
                    "Cabeza", "NAVIDAD_2026", 0, LocalDate.of(2027, 1, 7)),
            new Prenda("PRENDA_TRAJE_NOEL", "Traje de Papá Noel",
                    "Rojo, con cinturón y hebilla dorada. Se ve desde que Nori es cría.",
                    "Cuerpo", "NAVIDAD_2026", 500, LocalDate.of(2027, 1, 7))
    );

    /**
     * Un objeto de la casa de Nori (T-068a): algo que se coloca en una casilla
     * del cuarto (T-112a: casillas con productos: techo, pared, suelo, ventana,
     * cortina, cama, libreria, lampara_techo, alfombra, mesilla, despertador,
     * sillon, lampara_leer; planta, sin productos). La casilla es la categoría,
     * en minúscula como en casillas_nori_v1.json del core (un objeto puesto por
     * casilla). Básica en la colección CASA a 0 puntos (de serie); Brote en
     * BROTE. Precios provisionales hasta la revisión final de la economía. Se
     * vende a [precio]; con [hasta] lleva una oferta de temporada, con el mismo
     * criterio que las prendas.
     */
    private record Objeto(String codigo, String nombre, String descripcion, String sitio,
                          String coleccion, int precio, LocalDate hasta) {}

    // Los códigos y las casillas tienen que coincidir con los del core
    // (assets/cuarto/casillas_nori_v1.json). Los precios y los textos son
    // provisionales hasta tener el arte. Se usa VERSION_CORE_CASA: el mismo
    // core 0.65.0 que los fondos.
    // Retirados el 2-dic-2026 (T-111d, V46): OBJETO_COJIN_GRANDE,
    // OBJETO_PILA_LIBROS, OBJETO_FAROLILLO, OBJETO_BANDERINES y
    // OBJETO_LUCES_INVIERNO se quedaron sin casilla en el cuarto. Al salir de
    // esta lista el arranque los pone activo=false; quien los tiene los
    // conserva (en el inventario, no puestos). Para reactivarlos, ver
    // «Reactivar algo retirado» en la cabecera de la clase.
    // El 2-dic-2026 (T-112a) se retiraron también OBJETO_ESTERA_HOJAS,
    // OBJETO_MONSTERA, OBJETO_GIRASOL, OBJETO_BONSAI y OBJETO_LAMPARA_PIE: la
    // primera tanda de arte los sustituye; la planta se queda sin productos.
    // Al salir de la lista el arranque los pone activo=false y quien los tiene
    // los conserva.
    static final List<Objeto> OBJETOS = List.of(
            // La básica: de serie, a 0. El core las consigue solas al abrir el cuarto.
            // OBJETO_ALFOMBRA_REDONDA es la alfombra básica y el regalo de bienvenida.
            new Objeto("OBJETO_ALFOMBRA_REDONDA", "Alfombra redonda",
                    "Redonda y mullida: el primer regalo de la casa.", "alfombra", "CASA", 0, null),
            new Objeto("OBJETO_TECHO_BASICA", "Techo sencillo",
                    "Vigas claras de madera, de lado a lado.", "techo", "CASA", 0, null),
            new Objeto("OBJETO_PARED_BASICA", "Pared sencilla",
                    "Crema y tranquila, para empezar.", "pared", "CASA", 0, null),
            new Objeto("OBJETO_SUELO_BASICA", "Suelo sencillo",
                    "Tablas de madera cálida.", "suelo", "CASA", 0, null),
            new Objeto("OBJETO_VENTANA_BASICA", "Ventana sencilla",
                    "Para ver el cielo cambiar con el día.", "ventana", "CASA", 0, null),
            new Objeto("OBJETO_CORTINA_BASICA", "Cortinas de lino",
                    "Ligeras, recogidas a los lados.", "cortina", "CASA", 0, null),
            new Objeto("OBJETO_CAMA_BASICA", "Cama sencilla",
                    "Para que Nori descanse.", "cama", "CASA", 0, null),
            new Objeto("OBJETO_LIBRERIA_BASICA", "Librería sencilla",
                    "Estantes vacíos, esperando a llenarse.", "libreria", "CASA", 0, null),
            new Objeto("OBJETO_LAMPARA_TECHO_BASICA", "Lámpara de techo sencilla",
                    "Una luz suave sobre el cuarto.", "lampara_techo", "CASA", 0, null),
            // La colección Brote.
            new Objeto("OBJETO_DESPERTADOR_BROTE", "Despertador Brote",
                    "Con hojitas por campanas.", "despertador", "BROTE", 250, null),
            new Objeto("OBJETO_TECHO_BROTE", "Techo Brote",
                    "Vigas con hojas trepadoras.", "techo", "BROTE", 300, null),
            new Objeto("OBJETO_LAMPARA_TECHO_BROTE", "Lámpara de techo Brote",
                    "Luz cálida para todo el cuarto.", "lampara_techo", "BROTE", 300, null),
            new Objeto("OBJETO_ALFOMBRA_BROTE", "Alfombra de hojas",
                    "Hojas suaves para que Nori pise blandito.", "alfombra", "BROTE", 300, null),
            new Objeto("OBJETO_MESILLA_BROTE", "Mesilla Brote",
                    "Dos cajones y un brote en el tirador.", "mesilla", "BROTE", 350, null),
            new Objeto("OBJETO_CORTINA_BROTE", "Cortinas Brote",
                    "Con lazos verdes como hojas.", "cortina", "BROTE", 350, null),
            new Objeto("OBJETO_PARED_BROTE", "Pared Brote",
                    "Papel pintado con brotes, como Nori.", "pared", "BROTE", 400, null),
            new Objeto("OBJETO_SUELO_BROTE", "Suelo Brote",
                    "Madera en espiga, cálida al pisar.", "suelo", "BROTE", 400, null),
            new Objeto("OBJETO_VENTANA_BROTE", "Ventana Brote",
                    "Con arco y un brote encima.", "ventana", "BROTE", 400, null),
            new Objeto("OBJETO_LAMPARA_LEER_BROTE", "Lámpara de leer Brote",
                    "Para leer junto a Nori.", "lampara_leer", "BROTE", 400, null),
            new Objeto("OBJETO_CAMA_BROTE", "Cama Brote",
                    "Manta verde y un brote en el cabecero.", "cama", "BROTE", 600, null),
            new Objeto("OBJETO_LIBRERIA_BROTE", "Librería Brote",
                    "Con un brote tallado arriba.", "libreria", "BROTE", 700, null),
            new Objeto("OBJETO_SILLON_BROTE", "Sillón Brote",
                    "Mullido, con un cojín de hoja.", "sillon", "BROTE", 700, null)
    );

    @Override
    public void run(String... args) {
        inicializarLogros();
        inicializarProductos();
    }

    private void inicializarLogros() {
        int creados = 0;
        for (String[] datos : LOGROS) {
            String codigo = datos[0];
            if (logroDAO.findByCodigo(codigo) != null) {
                continue; // ya existe, no lo tocamos
            }
            Logro logro = new Logro(datos[0], datos[1], datos[2], datos[3], datos[4],
                    Integer.parseInt(datos[5]), null);
            logroDAO.save(logro);
            creados++;
        }

        if (creados > 0) {
            log.info("Logros genéricos nuevos creados: {}", creados);
        } else {
            log.info("Logros genéricos: nada nuevo que crear (todos ya existían).");
        }

        // Retirada: un logro que desaparece del catálogo debe dejar de
        // ofrecerse. Antes solo se creaba, nunca se retiraba, y los logros
        // viejos seguían activos en producción — hizo falta una migración
        // manual cada vez (V6, V7, V10).
        //
        // Solo se tocan los genéricos del motor (origenApp null): los logros
        // propios de cada app no aparecen en esta lista y desactivarlos
        // rompería el catálogo de la otra app.
        Set<String> codigosVigentesLogros = Arrays.stream(LOGROS)
                .map(datos -> datos[0])
                .collect(Collectors.toSet());

        List<Logro> candidatosRetiradaLogros = new ArrayList<>();
        for (Logro existente : logroDAO.findAll()) {
            if (existente.getOrigenApp() != null) {
                continue; // de otra app, no es asunto del motor
            }
            if (!existente.isActivo()) {
                continue; // ya estaba retirado
            }
            if (codigosVigentesLogros.contains(existente.getCodigo())) {
                continue; // sigue vigente
            }
            candidatosRetiradaLogros.add(existente);
        }

        // Tope de seguridad: el catálogo genérico del motor es pequeño y estable.
        // Si de golpe hay que retirar más de la mitad de lo que hay, es mucho más
        // probable que otro módulo esté creando entradas sin origenApp que que
        // hayamos retirado medio catálogo a propósito. Se avisa y no se toca nada.
        if (candidatosRetiradaLogros.size() > codigosVigentesLogros.size()) {
            log.error("Retirada de logros abortada: {} candidatos superan el tope de {} códigos vigentes. Códigos afectados: {}",
                    candidatosRetiradaLogros.size(), codigosVigentesLogros.size(),
                    candidatosRetiradaLogros.stream().map(Logro::getCodigo).collect(Collectors.joining(", ")));
            return;
        }

        int retiradosLogros = 0;
        for (Logro existente : candidatosRetiradaLogros) {
            existente.setActivo(false);
            logroDAO.update(existente);
            retiradosLogros++;
            log.warn("Logro retirado del catálogo: {}", existente.getCodigo());
        }

        if (retiradosLogros > 0) {
            log.warn("Logros desactivados por no estar ya en el catálogo: {}", retiradosLogros);
        }
    }

    private void inicializarProductos() {
        int creados = 0;
        for (String[] datos : PRODUCTOS) {
            String codigo = datos[0];
            if (productoDAO.findByCodigo(codigo) != null) {
                continue; // ya existe, no lo tocamos
            }
            Producto producto = new Producto(
                    codigo,
                    datos[1],
                    datos[2],
                    datos[3],
                    datos[4],
                    Integer.parseInt(datos[5]),
                    null
            );
            productoDAO.save(producto);
            creados++;
        }

        creados += inicializarPrendas();
        creados += inicializarComidas();
        creados += inicializarFondos();
        creados += inicializarObjetos();

        if (creados > 0) {
            log.info("Productos nuevos creados: {}", creados);
        } else {
            log.info("Productos: nada nuevo que crear (todos ya existían).");
        }

        // Retirada: un producto que desaparece del catálogo debe dejar de
        // ofrecerse. Antes solo se creaba, nunca se retiraba, y los productos
        // viejos seguían activos en producción — hizo falta una migración manual
        // cada vez (V6, V7, V10).
        //
        // Solo se tocan los genéricos del motor (origenApp null): los productos
        // propios de cada app no aparecen en esta lista y desactivarlos rompería
        // el catálogo de la otra app.
        // Las prendas también son genéricas (origenApp null): si no estuvieran
        // aquí, el siguiente arranque las retiraría.
        // Y las comidas nuevas, los fondos (hoy ninguno) y los objetos del cuarto, por lo mismo.
        Set<String> codigosVigentes = Stream.of(
                        Arrays.stream(PRODUCTOS).map(datos -> datos[0]),
                        PRENDAS.stream().map(Prenda::codigo),
                        COMIDAS.stream().map(Comida::codigo),
                        FONDOS.stream().map(Fondo::codigo),
                        OBJETOS.stream().map(Objeto::codigo))
                .flatMap(c -> c)
                .collect(Collectors.toSet());

        List<Producto> candidatosRetirada = new ArrayList<>();
        for (Producto existente : productoDAO.findAll()) {
            if (existente.getOrigenApp() != null) {
                continue; // de otra app, no es asunto del motor
            }
            if (!existente.isActivo()) {
                continue; // ya estaba retirado
            }
            if (codigosVigentes.contains(existente.getCodigo())) {
                continue; // sigue vigente
            }
            candidatosRetirada.add(existente);
        }

        // Tope de seguridad: el catálogo genérico del motor es pequeño y estable.
        // Si de golpe hay que retirar más de la mitad de lo que hay, es mucho más
        // probable que otro módulo esté creando entradas sin origenApp que que
        // hayamos retirado medio catálogo a propósito. Se avisa y no se toca nada.
        if (candidatosRetirada.size() > codigosVigentes.size()) {
            log.error("Retirada de productos abortada: {} candidatos superan el tope de {} códigos vigentes. Códigos afectados: {}",
                    candidatosRetirada.size(), codigosVigentes.size(),
                    candidatosRetirada.stream().map(Producto::getCodigo).collect(Collectors.joining(", ")));
            return;
        }

        int retirados = 0;
        for (Producto existente : candidatosRetirada) {
            existente.setActivo(false);
            productoDAO.update(existente);
            retirados++;
            log.warn("Producto retirado del catálogo: {}", existente.getCodigo());
        }

        if (retirados > 0) {
            log.warn("Productos desactivados por no estar ya en el catálogo: {}", retirados);
        }
    }

    /**
     * Crea las prendas que falten, con su colección, su versión mínima del
     * core y su oferta. Una prenda que ya existe no se toca, salvo que no
     * tenga ninguna oferta: entonces se le pone la suya (sin oferta se
     * vendería a su precio para siempre).
     *
     * La oferta empieza el día anterior al del alta en UTC: así ya ha
     * empezado en todas las zonas, también en las que van por detrás de UTC
     * (la compra mira el día en la zona del usuario). Una APK anterior a
     * 0.56.0 no la ve, así que empezar un día antes no adelanta nada.
     *
     * @return cuántas prendas se han creado.
     */
    private int inicializarPrendas() {
        LocalDate desde = LocalDate.ofInstant(reloj.ahora(), ZoneOffset.UTC).minusDays(1);
        int creadas = 0;
        for (Prenda datos : PRENDAS) {
            Producto producto = productoDAO.findByCodigo(datos.codigo());
            if (producto == null) {
                producto = new Producto(datos.codigo(), datos.nombre(), datos.descripcion(),
                        datos.sitio(), "EQUIPABLE", datos.precio(), null);
                producto.setColeccion(datos.coleccion());
                producto.setVersionMinimaCore(VERSION_CORE_PRENDAS);
                productoDAO.save(producto);
                creadas++;
            }
            if (ofertaDAO.deProducto(producto.getProductoId()).isEmpty()) {
                LocalDate inicio = desde.isAfter(datos.hasta()) ? datos.hasta() : desde;
                ofertaDAO.save(new Oferta(producto, inicio, datos.hasta(), datos.precio()));
                log.info("Oferta de {}: del {} al {}, a {}", datos.codigo(), inicio, datos.hasta(), datos.precio());
            }
        }
        return creadas;
    }

    /**
     * Crea las comidas nuevas que falten (CONSUMIBLE, categoría «Consumible»,
     * versión mínima del core 0.65.0). Una comida que ya existe no se toca.
     * Las de temporada reciben su oferta igual que las prendas (mismo
     * criterio de inicio); las demás no llevan oferta y se venden siempre.
     *
     * @return cuántas comidas se han creado.
     */
    private int inicializarComidas() {
        LocalDate desde = LocalDate.ofInstant(reloj.ahora(), ZoneOffset.UTC).minusDays(1);
        int creadas = 0;
        for (Comida datos : COMIDAS) {
            Producto producto = productoDAO.findByCodigo(datos.codigo());
            if (producto == null) {
                producto = new Producto(datos.codigo(), datos.nombre(), datos.descripcion(),
                        "Consumible", "CONSUMIBLE", datos.precio(), null);
                producto.setColeccion(datos.coleccion());
                producto.setVersionMinimaCore(VERSION_CORE_COMIDAS);
                productoDAO.save(producto);
                creadas++;
            }
            if (datos.hasta() != null && ofertaDAO.deProducto(producto.getProductoId()).isEmpty()) {
                LocalDate inicio = desde.isAfter(datos.hasta()) ? datos.hasta() : desde;
                ofertaDAO.save(new Oferta(producto, inicio, datos.hasta(), datos.precio()));
                log.info("Oferta de {}: del {} al {}, a {}", datos.codigo(), inicio, datos.hasta(), datos.precio());
            }
        }
        return creadas;
    }

    /**
     * Da de alta los fondos de la casa de Nori (T-067a). Se crean una vez,
     * por código, y lo que ya existe no se toca. Sin oferta: se venden siempre
     * a su precio, como los temas. Hoy FONDOS está vacía (T-111d) y no crea nada.
     *
     * @return cuántos fondos se han creado.
     */
    private int inicializarFondos() {
        int creados = 0;
        for (Fondo datos : FONDOS) {
            if (productoDAO.findByCodigo(datos.codigo()) != null) {
                continue; // ya existe, no lo tocamos
            }
            Producto producto = new Producto(datos.codigo(), datos.nombre(), datos.descripcion(),
                    "Fondo", "EQUIPABLE", datos.precio(), null);
            producto.setColeccion("CASA");
            producto.setVersionMinimaCore(VERSION_CORE_CASA);
            productoDAO.save(producto);
            creados++;
        }
        return creados;
    }

    /**
     * Da de alta los objetos de la casa de Nori (T-068a). Se crean una vez, por
     * código, y lo que ya existe no se toca, salvo una oferta que le falte: las
     * luces de invierno reciben la suya con el mismo criterio que las prendas
     * (inicio el día anterior en UTC; solo si no tiene ninguna oferta).
     *
     * @return cuántos objetos se han creado.
     */
    private int inicializarObjetos() {
        LocalDate desde = LocalDate.ofInstant(reloj.ahora(), ZoneOffset.UTC).minusDays(1);
        int creados = 0;
        for (Objeto datos : OBJETOS) {
            Producto producto = productoDAO.findByCodigo(datos.codigo());
            if (producto == null) {
                producto = new Producto(datos.codigo(), datos.nombre(), datos.descripcion(),
                        datos.sitio(), "EQUIPABLE", datos.precio(), null);
                producto.setColeccion(datos.coleccion());
                producto.setVersionMinimaCore(VERSION_CORE_CASA);
                productoDAO.save(producto);
                creados++;
            }
            if (datos.hasta() != null && ofertaDAO.deProducto(producto.getProductoId()).isEmpty()) {
                LocalDate inicio = desde.isAfter(datos.hasta()) ? datos.hasta() : desde;
                ofertaDAO.save(new Oferta(producto, inicio, datos.hasta(), datos.precio()));
                log.info("Oferta de {}: del {} al {}, a {}", datos.codigo(), inicio, datos.hasta(), datos.precio());
            }
        }
        return creados;
    }
}
