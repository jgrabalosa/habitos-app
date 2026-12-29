package com.norday.conocimiento.contenido;

import com.norday.conocimiento.contenido.ResumenImportacion.Cuenta;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.repository.IContenidoDAO;
import com.norday.conocimiento.service.LogrosSubtemas;
import com.norday.conocimiento.service.RelojConocimiento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Carga en la base la carpeta de contenido que lee {@link LectorContenido}: crea lo nuevo, pone al día lo que
 * cambia y retira lo que ya no está. Nunca borra una píldora, un reto, una ruta, una fuente ni una rama, y no
 * lee ni escribe nada de los usuarios (repasos, respuestas, lecturas). Todo en una transacción: si algo falla,
 * no queda nada escrito. Primero comprueba todo contra la base y solo después escribe.
 *
 * Es una clase para llamar desde Java, a mano: el arranque normal del servidor nunca importa. Lanzarlo dos
 * veces con la misma carpeta no cambia nada la segunda. El formato y las reglas, en
 * {@code docs/funcionamiento/contenido-conocimiento.md}.
 */
@Service
public class ImportadorContenido {

    private static final Logger log = LoggerFactory.getLogger(ImportadorContenido.class);
    private static final int MAX_LIBRO_ORIGEN = 200;

    @Autowired
    private LectorContenido lector;

    @Autowired
    private IContenidoDAO dao;

    @Autowired
    private RelojConocimiento reloj;

    @Autowired
    private LogrosSubtemas logrosSubtemas;

    /**
     * @throws ContenidoInvalidoException si la carpeta no vale, o si chocaría con lo que hay en la base (un
     *                                    texto que cambia sin subir {@code version}, un reto de otra píldora);
     *                                    en los dos casos no se ha escrito nada.
     */
    @Transactional
    public ResumenImportacion importar(Path carpeta) {
        ContenidoLeido leido = lector.leer(carpeta);
        ResumenImportacion resumen = new Carga(leido).ejecutar();
        dao.flush();
        logrosSubtemas.ponerCatalogoAlDia();
        log.info("Importación de contenido de Conocimiento:\n{}", resumen.texto());
        return resumen;
    }

    // ------------------------------------------------------------------ ayudas

    /** Apunta si un setter ha cambiado algo: lo que no cambia no se toca. */
    private static final class Cambio {
        boolean hubo;

        <T> void poner(T actual, T nuevo, Consumer<T> setter) {
            if (!Objects.equals(actual, nuevo)) {
                setter.accept(nuevo);
                hubo = true;
            }
        }
    }

    private static final class Contador {
        int creadas;
        int actualizadas;
        int retiradas;
        int sinCambios;

        Cuenta cuenta() {
            return new Cuenta(creadas, actualizadas, retiradas, sinCambios);
        }
    }

    private static String cortar(String texto, int maximo) {
        return texto.codePointCount(0, texto.length()) <= maximo ? texto
                : texto.substring(0, texto.offsetByCodePoints(0, maximo));
    }

    private static boolean mismoReto(Reto guardado, RetoLeido leido) {
        return guardado.isInmediato() == leido.inmediato()
                && guardado.getEnunciado().equals(leido.enunciado())
                && guardado.getOpciones().equals(leido.opciones())
                && guardado.getIndiceCorrecta() == leido.correcta()
                && Objects.equals(guardado.getExplicacion(), leido.explicacion());
    }

    // ------------------------------------------------------------------- la carga

    /** Una importación, con su estado propio. */
    private final class Carga {
        private final ContenidoLeido c;
        private final List<Problema> avisos;
        private final List<PildoraLeida> aprobadas;
        private final Set<String> codigosAprobadas;
        private final Map<String, Pildora> existentes = new LinkedHashMap<>();
        private final Map<String, FuenteLeida> fuentesLeidas = new HashMap<>();
        private final Map<String, Categoria> ramas = new LinkedHashMap<>();
        private final Map<String, Fuente> fuentes = new HashMap<>();
        private final Map<String, Temario> rutas = new LinkedHashMap<>();

        Carga(ContenidoLeido c) {
            this.c = c;
            this.avisos = new ArrayList<>(c.avisos());
            this.aprobadas = c.pildoras().stream().filter(p -> p.estado() == EstadoContenido.APROBADA).toList();
            this.codigosAprobadas = aprobadas.stream().map(PildoraLeida::codigo).collect(Collectors.toSet());
            c.fuentes().forEach(f -> fuentesLeidas.put(f.codigo(), f));
        }

        ResumenImportacion ejecutar() {
            for (Pildora p : dao.findPildorasConCodigo()) {
                existentes.put(p.getCodigo(), p);
            }
            comprobar();

            Cuenta cRamas = cargarRamas();
            Cuenta cFuentes = cargarFuentes();
            Cuenta cRutas = cargarRutas();
            Contador pildoras = new Contador();
            Contador retos = new Contador();
            Map<String, Pildora> cargadas = new HashMap<>();
            for (PildoraLeida l : aprobadas) {
                cargadas.put(l.codigo(), cargarPildora(l, pildoras));
            }
            for (PildoraLeida l : aprobadas) {
                cargarRetos(l, cargadas.get(l.codigo()), retos);
            }
            retirar(pildoras, retos);
            return new ResumenImportacion(cRamas, cFuentes, cRutas, pildoras.cuenta(), retos.cuenta(), avisos);
        }

        // -------------------------------------------------------- comprobar, sin escribir

        private void comprobar() {
            List<Problema> errores = new ArrayList<>();
            Map<String, Reto> retosDeLaBase = new HashMap<>();
            dao.findRetosPorCodigo(aprobadas.stream().flatMap(p -> p.retos().stream()).map(RetoLeido::codigo)
                    .collect(Collectors.toSet())).forEach(r -> retosDeLaBase.put(r.getCodigo(), r));

            for (PildoraLeida l : aprobadas) {
                Pildora guardada = existentes.get(l.codigo());
                if (guardada != null && guardada.isActiva()) {
                    if (l.version() < guardada.getVersion()) {
                        errores.add(new Problema(Gravedad.ERROR, l.fichero(), "version", "es la " + l.version()
                                + " y la base ya tiene la " + guardada.getVersion() + ": una versión no baja"));
                    } else if (l.version() == guardada.getVersion() && textoCambiado(guardada, l)) {
                        errores.add(new Problema(Gravedad.ERROR, l.fichero(), "version",
                                "el texto, los dibujos, las animaciones o los retos han cambiado y version sigue"
                                        + " siendo la " + l.version() + ": súbela"));
                    }
                }
                for (int i = 0; i < l.retos().size(); i++) {
                    Reto deLaBase = retosDeLaBase.get(l.retos().get(i).codigo());
                    if (deLaBase != null && !Objects.equals(deLaBase.getPildora().getCodigo(), l.codigo())) {
                        errores.add(new Problema(Gravedad.ERROR, l.fichero(), "retos[" + i + "].codigo",
                                "el reto «" + deLaBase.getCodigo() + "» ya es de otra píldora en la base («"
                                        + deLaBase.getPildora().getCodigo() + "»)"));
                    }
                }
            }
            if (!errores.isEmpty()) {
                List<Problema> todos = new ArrayList<>(errores);
                todos.addAll(avisos);
                throw new ContenidoInvalidoException(todos);
            }
        }

        private boolean textoCambiado(Pildora guardada, PildoraLeida l) {
            if (!guardada.getTitulo().equals(l.titulo()) || !guardada.getPreviewCorto().equals(l.gancho())
                    || !TextoPildora.iguales(dao.findTarjetas(guardada.getPildoraId()), l.tarjetas())) {
                return true;
            }
            Map<String, RetoLeido> delFichero = new HashMap<>();
            l.retos().forEach(r -> delFichero.put(r.codigo(), r));
            List<Reto> activos = dao.findRetos(guardada.getPildoraId()).stream().filter(Reto::isActivo).toList();
            if (activos.size() != delFichero.size()) {
                return true;
            }
            for (Reto r : activos) {
                RetoLeido leido = delFichero.get(r.getCodigo());
                if (leido == null || !mismoReto(r, leido)) {
                    return true;
                }
            }
            return false;
        }

        // ------------------------------------------------------------------- ramas

        private Cuenta cargarRamas() {
            for (Categoria r : dao.findRamas()) {
                if (r.getCodigo() != null) {
                    ramas.put(r.getCodigo(), r);
                }
            }
            Contador n = new Contador();
            for (RamaLeida l : c.ramas()) {
                Categoria r = ramas.get(l.codigo());
                if (r == null) {
                    ramas.put(l.codigo(), dao.guardar(new Categoria(l.codigo(), l.nombre(), l.descripcion(),
                            l.color(), l.icono(), l.orden())));
                    n.creadas++;
                    continue;
                }
                Cambio ch = new Cambio();
                ch.poner(r.getNombre(), l.nombre(), r::setNombre);
                ch.poner(r.getDescripcion(), l.descripcion(), r::setDescripcion);
                ch.poner(r.getColor(), l.color(), r::setColor);
                ch.poner(r.getIcono(), l.icono(), r::setIcono);
                ch.poner(r.getOrden(), l.orden(), r::setOrden);
                if (ch.hubo) {
                    n.actualizadas++;
                } else {
                    n.sinCambios++;
                }
            }
            Set<String> delFichero = c.ramas().stream().map(RamaLeida::codigo).collect(Collectors.toSet());
            ramas.keySet().stream().filter(codigo -> !delFichero.contains(codigo)).forEach(codigo ->
                    avisos.add(new Problema(Gravedad.AVISO, "ramas.yaml", null, "la rama «" + codigo
                            + "» está en la base y ya no está en ramas.yaml: se queda, porque una rama no se puede"
                            + " desactivar")));
            return n.cuenta();
        }

        // ----------------------------------------------------------------- fuentes

        private Cuenta cargarFuentes() {
            for (Fuente f : dao.findFuentes()) {
                fuentes.put(f.getCodigo(), f);
            }
            Contador n = new Contador();
            for (FuenteLeida l : c.fuentes()) {
                Fuente f = fuentes.get(l.codigo());
                if (f == null) {
                    f = new Fuente(l.codigo(), l.tipo(), l.titulo(), l.autor());
                    f.setAnio(l.anio());
                    f.setUrl(l.url());
                    f.setLicencia(l.licencia());
                    fuentes.put(l.codigo(), dao.guardar(f));
                    n.creadas++;
                    continue;
                }
                Cambio ch = new Cambio();
                ch.poner(f.getTipo(), l.tipo(), f::setTipo);
                ch.poner(f.getTitulo(), l.titulo(), f::setTitulo);
                ch.poner(f.getAutor(), l.autor(), f::setAutor);
                ch.poner(f.getAnio(), l.anio(), f::setAnio);
                ch.poner(f.getUrl(), l.url(), f::setUrl);
                ch.poner(f.getLicencia(), l.licencia(), f::setLicencia);
                if (ch.hubo) {
                    n.actualizadas++;
                } else {
                    n.sinCambios++;
                }
            }
            return n.cuenta();
        }

        // ------------------------------------------------------------------- rutas

        /** ¿Se va a retirar esta píldora de la base? Activa, con código y que la carpeta ni aprueba ni tiene en borrador. */
        private boolean seRetira(Pildora p) {
            return p.isActiva() && !codigosAprobadas.contains(p.getCodigo())
                    && !c.codigosEnBorrador().contains(p.getCodigo());
        }

        /** Las rutas que, tras la importación, tienen alguna píldora activa. */
        private Set<String> rutasVivas() {
            Set<String> vivas = new HashSet<>();
            aprobadas.forEach(p -> vivas.add(p.rutaCodigo()));
            for (Pildora p : existentes.values()) {
                // Un borrador cargado y activo sigue como estaba, en su ruta de la base.
                if (p.isActiva() && p.getTemario() != null && !codigosAprobadas.contains(p.getCodigo())
                        && !seRetira(p)) {
                    vivas.add(p.getTemario().getCodigo());
                }
            }
            for (Pildora p : dao.findPildorasActivasSinCodigo()) {
                if (p.getTemario() != null) {
                    vivas.add(p.getTemario().getCodigo());
                }
            }
            return vivas;
        }

        private Cuenta cargarRutas() {
            Set<String> vivas = rutasVivas();
            for (Temario t : dao.findRutas()) {
                rutas.put(t.getCodigo(), t);
            }
            Contador n = new Contador();
            for (RutaLeida l : c.rutas()) {
                boolean viva = vivas.contains(l.codigo());
                Categoria rama = ramas.get(l.ramaCodigo());
                Temario t = rutas.get(l.codigo());
                if (t == null) {
                    if (viva) {
                        rutas.put(l.codigo(), dao.guardar(new Temario(l.codigo(), rama, l.titulo(),
                                l.descripcion(), l.orden())));
                        n.creadas++;
                    }
                    continue;
                }
                boolean estabaActiva = t.isActivo();
                Cambio ch = new Cambio();
                if (t.getCategoria().getCategoriaId() != rama.getCategoriaId()) {
                    t.setCategoria(rama);
                    ch.hubo = true;
                }
                ch.poner(t.getTitulo(), l.titulo(), t::setTitulo);
                ch.poner(t.getDescripcion(), l.descripcion(), t::setDescripcion);
                ch.poner(t.getOrden(), l.orden(), t::setOrden);
                ch.poner(t.isActivo(), viva, t::setActivo);
                if (!ch.hubo) {
                    n.sinCambios++;
                } else if (estabaActiva && !viva) {
                    n.retiradas++;
                } else {
                    n.actualizadas++;
                }
            }
            Set<String> delFichero = c.rutas().stream().map(RutaLeida::codigo).collect(Collectors.toSet());
            for (Temario t : rutas.values()) {
                if (delFichero.contains(t.getCodigo())) {
                    continue;
                }
                if (t.isActivo()) {
                    t.setActivo(false);
                    n.retiradas++;
                } else {
                    n.sinCambios++;
                }
            }
            return n.cuenta();
        }

        // ---------------------------------------------------------------- píldoras

        private Pildora cargarPildora(PildoraLeida l, Contador n) {
            Pildora p = existentes.get(l.codigo());
            boolean nueva = p == null;
            if (nueva) {
                p = new Pildora();
                p.setFechaCreacion(reloj.ahoraUtc());
            }
            Temario ruta = rutas.get(l.rutaCodigo());
            Categoria rama = ramas.get(l.ramaCodigo());
            FuenteLeida primera = fuentesLeidas.get(l.fuentes().get(0));
            String libro = primera.autor() == null ? primera.titulo() : primera.autor() + ", " + primera.titulo();

            Cambio ch = new Cambio();
            ch.poner(p.getCodigo(), l.codigo(), p::setCodigo);
            ch.poner(p.getTitulo(), l.titulo(), p::setTitulo);
            ch.poner(p.getPreviewCorto(), l.gancho(), p::setPreviewCorto);
            ch.poner(p.getContenidoCompleto(), TextoPildora.completo(l.tarjetas()), p::setContenidoCompleto);
            ch.poner(p.getLibroOrigen(), cortar(libro, MAX_LIBRO_ORIGEN), p::setLibroOrigen);
            ch.poner(p.getImagenUrl(), l.imagenUrl(), p::setImagenUrl);
            ch.poner(p.isActiva(), true, p::setActiva);
            if (p.getTemario() == null || p.getTemario().getTemarioId() != ruta.getTemarioId()) {
                p.setTemario(ruta);
                ch.hubo = true;
            }
            ch.poner(p.getOrdenTemario(), l.orden(), p::setOrdenTemario);
            ch.poner(p.getNivel(), l.nivel(), p::setNivel);
            ch.poner(p.getVersion(), l.version(), p::setVersion);
            ch.poner(p.getLicencia(), l.licencia(), p::setLicencia);
            ch.poner(p.getTipo(), l.tipo(), p::setTipo);
            ch.poner(p.getHilo(), l.hilo(), p::setHilo);
            ch.poner(p.getEstructura(), l.estructura(), p::setEstructura);
            ch.poner(p.getVisual(), l.visual(), p::setVisual);
            ch.poner(p.isAplicarHoy(), l.aplicarHoy(), p::setAplicarHoy);
            ch.poner(p.isRefutaMito(), l.mito() != null, p::setRefutaMito);
            ch.poner(p.getMito(), l.mito(), p::setMito);
            ch.poner(p.getMinutos(), l.minutos(), p::setMinutos);
            ch.poner(p.getHechoPor(), l.hechoPor(), p::setHechoPor);
            ch.poner(p.getJuicio(), l.juicio(), p::setJuicio);
            ch.poner(p.getAudio(), l.audio() == null ? "ninguno" : l.audio().tipo(), p::setAudio);
            ch.poner(p.getAudioUrl(), l.audio() == null ? null : l.audio().url(), p::setAudioUrl);
            ch.poner(p.getAudioSegundos(), l.audio() == null ? null : l.audio().segundos(), p::setAudioSegundos);
            if (nueva) {
                dao.guardar(p);
            }

            if (rehacerHijos(p, l, rama, nueva)) {
                ch.hubo = true;
            }
            if (nueva) {
                n.creadas++;
            } else if (ch.hubo) {
                n.actualizadas++;
            } else {
                n.sinCambios++;
            }
            return p;
        }

        /**
         * Tarjetas, fuentes, autores y categoría: solo si algo ha cambiado se borran todas las de la píldora, se
         * hace flush y se insertan (Hibernate inserta antes de borrar: sin el flush saltan los UNIQUE).
         */
        private boolean rehacerHijos(Pildora p, PildoraLeida l, Categoria rama, boolean nueva) {
            int id = p.getPildoraId();
            List<PildoraTarjeta> tarjetas = nueva ? List.of() : dao.findTarjetas(id);
            List<PildoraFuente> pFuentes = nueva ? List.of() : dao.findFuentes(id);
            List<PildoraAutor> pAutores = nueva ? List.of() : dao.findAutores(id);
            List<PildoraCategoria> pCategorias = nueva ? List.of() : dao.findCategorias(id);

            boolean cambianTarjetas = !TextoPildora.iguales(tarjetas, l.tarjetas());
            boolean cambianFuentes = !pFuentes.stream().map(f -> f.getFuente().getCodigo()).toList()
                    .equals(l.fuentes());
            boolean cambianAutores = !pAutores.stream().map(PildoraAutor::getNombre).toList().equals(l.autores());
            boolean cambiaCategoria = !(pCategorias.size() == 1 && pCategorias.get(0).isEsPrincipal()
                    && pCategorias.get(0).getCategoria().getCategoriaId() == rama.getCategoriaId());

            if (cambianTarjetas) {
                tarjetas.forEach(dao::borrarHijo);
            }
            if (cambianFuentes) {
                pFuentes.forEach(dao::borrarHijo);
            }
            if (cambianAutores) {
                pAutores.forEach(dao::borrarHijo);
            }
            if (cambiaCategoria) {
                pCategorias.forEach(dao::borrarHijo);
            }
            if (!nueva && (cambianTarjetas || cambianFuentes || cambianAutores || cambiaCategoria)) {
                dao.flush();
            }

            if (cambiaCategoria) {
                dao.guardar(new PildoraCategoria(p, rama, true));
            }
            if (cambianTarjetas) {
                int orden = 1;
                for (TarjetaLeida t : l.tarjetas()) {
                    PildoraTarjeta nueva1 = new PildoraTarjeta(p, orden++, t.texto(), t.tipo());
                    nueva1.setVisualSvg(t.visualSvg());
                    nueva1.setVisualAnimado(t.visualAnimado());
                    dao.guardar(nueva1);
                }
            }
            if (cambianFuentes) {
                int orden = 1;
                for (String codigo : l.fuentes()) {
                    dao.guardar(new PildoraFuente(p, fuentes.get(codigo), orden++));
                }
            }
            if (cambianAutores) {
                int orden = 1;
                for (String nombre : l.autores()) {
                    dao.guardar(new PildoraAutor(p, nombre, orden++));
                }
            }
            return cambianTarjetas || cambianFuentes || cambianAutores || cambiaCategoria;
        }

        // ------------------------------------------------------------------- retos

        private void cargarRetos(PildoraLeida l, Pildora p, Contador n) {
            Map<String, Reto> guardados = new LinkedHashMap<>();
            dao.findRetos(p.getPildoraId()).forEach(r -> guardados.put(r.getCodigo(), r));
            Set<String> delFichero = new HashSet<>();
            // En el orden del fichero: por él vuelven a los 1, 7 y 21 días.
            for (RetoLeido r : l.retos()) {
                delFichero.add(r.codigo());
                Reto g = guardados.get(r.codigo());
                if (g == null) {
                    g = new Reto(r.codigo(), p, r.enunciado(), r.opciones(), r.correcta(), r.explicacion());
                    g.setInmediato(r.inmediato());
                    dao.guardar(g);
                    n.creadas++;
                    continue;
                }
                Cambio ch = new Cambio();
                ch.poner(g.getEnunciado(), r.enunciado(), g::setEnunciado);
                if (!g.getOpciones().equals(r.opciones())) {
                    g.setOpciones(new ArrayList<>(r.opciones()));
                    ch.hubo = true;
                }
                ch.poner(g.getIndiceCorrecta(), r.correcta(), g::setIndiceCorrecta);
                ch.poner(g.getExplicacion(), r.explicacion(), g::setExplicacion);
                ch.poner(g.isInmediato(), r.inmediato(), g::setInmediato);
                ch.poner(g.isActivo(), true, g::setActivo);
                if (ch.hubo) {
                    n.actualizadas++;
                } else {
                    n.sinCambios++;
                }
            }
            for (Reto g : guardados.values()) {
                if (!delFichero.contains(g.getCodigo()) && g.isActivo()) {
                    g.setActivo(false);
                    n.retiradas++;
                }
            }
        }

        // ---------------------------------------------------------------- retiradas

        private void retirar(Contador pildoras, Contador retos) {
            for (Pildora p : existentes.values()) {
                if (seRetira(p)) {
                    p.setActiva(false);
                    pildoras.retiradas++;
                    for (Reto r : dao.findRetos(p.getPildoraId())) {
                        if (r.isActivo()) {
                            r.setActivo(false);
                            retos.retiradas++;
                        }
                    }
                } else if (!p.isActiva() && c.pildoras().stream().anyMatch(l -> l.estado() == EstadoContenido.RETIRADA
                        && l.codigo().equals(p.getCodigo()))) {
                    pildoras.sinCambios++;
                }
            }
        }
    }
}
