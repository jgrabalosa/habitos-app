package com.norday.core.service;

import com.norday.core.exception.ConflictoException;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Categoria;
import com.norday.core.model.Usuario;
import com.norday.core.model.dto.CategoriaEntradaDTO;
import com.norday.core.repository.ICategoriaDAO;
import com.norday.core.repository.IUsuarioDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * Las categorías de Norday (D-122): las de serie y las propias, comunes a las
 * apps. Quien las usa se entera por {@link OyenteCategorias}.
 */
@Service
public class CategoriaService {

    /** Tope de categorías propias (sin archivar) por usuario. */
    static final int MAX_PROPIAS = 20;
    static final int NOMBRE_MIN = 2;
    static final int NOMBRE_MAX = 30;
    static final int ICONO_MAX = 16;

    @Autowired
    private ICategoriaDAO categoriaDAO;

    @Autowired
    private IUsuarioDAO usuarioDAO;

    /** Spring recolecta aquí las apps que usan categorías. */
    @Autowired
    private List<OyenteCategorias> oyentes;

    @Autowired
    private TextosService textosService;

    /**
     * Crea una categoría propia. Validación (400), después el usuario
     * bloqueado (una app puede conceder un logro al crearla y los dos topes se
     * comprueban contando), después los conflictos (409). Código y esGlobal
     * los pone el servidor. Al final avisa a las apps
     * ({@link OyenteCategorias#alCrear}).
     */
    @Transactional
    public Categoria crear(Usuario creador, CategoriaEntradaDTO entrada) {
        String nombre = validar(entrada, creador);
        bloquear(creador);
        if (categoriaDAO.contarPropias(creador) >= MAX_PROPIAS) {
            throw new ConflictoException(textosService.texto("categoria.tope", creador, MAX_PROPIAS));
        }
        comprobarNombreLibre(creador, nombre, 0);

        // El código pertenece al catálogo global: lo pone la siembra, nunca el
        // cliente. Una categoría del usuario no se traduce, se muestra tal cual.
        Categoria categoria = new Categoria(null, nombre, null, null, entrada.getIcono(), false, 0, creador);
        categoriaDAO.save(categoria);
        for (OyenteCategorias oyente : oyentes) {
            oyente.alCrear(creador);
        }
        return categoria;
    }

    /** Cambia solo nombre e icono de una categoría propia (quien llama ya comprobó que es suya). */
    @Transactional
    public Categoria actualizar(int id, CategoriaEntradaDTO entrada) {
        Categoria existente = categoriaDAO.findById(id);
        Usuario creador = existente.getCreador();
        String nombre = validar(entrada, creador);
        bloquear(creador);
        comprobarNombreLibre(creador, nombre, id);
        existente.setNombre(nombre);
        existente.setIcono(entrada.getIcono());
        categoriaDAO.update(existente);
        return existente;
    }

    /**
     * «Borra» una categoría propia: la archiva (D-122). Sale de las listas y
     * no se puede elegir; la fila se queda. Cada app decide qué hace con lo
     * que la llevaba ({@link OyenteCategorias#alArchivar}): soltarla o
     * conservarla para su historial. Todo en la misma transacción,
     * con el usuario bloqueado primero. Una ya archivada o inexistente: nada.
     */
    @Transactional
    public void eliminar(int id) {
        Categoria existente = categoriaDAO.findById(id);
        if (existente == null || existente.isArchivada()) {
            return;
        }
        bloquear(existente.getCreador());
        for (OyenteCategorias oyente : oyentes) {
            oyente.alArchivar(id);
        }
        existente.setArchivada(true);
        categoriaDAO.update(existente);
    }

    /**
     * La categoría {@code id} si el usuario la puede poner: una global o una
     * suya sin archivar. Si no (ajena, archivada, inexistente o null), null:
     * quien la pide decide (una sesión se guarda sin ella).
     */
    public Categoria paraUsuario(Usuario usuario, Long id) {
        if (id == null || id <= 0 || id > Integer.MAX_VALUE) {
            return null;
        }
        Categoria categoria = categoriaDAO.findById(id.intValue());
        boolean vale = categoria != null
                && !categoria.isArchivada()
                && (categoria.isEsGlobal()
                    || (categoria.getCreador() != null
                        && categoria.getCreador().getUsuarioId() == usuario.getUsuarioId()));
        return vale ? categoria : null;
    }

    public Categoria buscarPorId(int id) {
        return categoriaDAO.findById(id);
    }

    public List<Categoria> obtenerPorUsuario(Usuario usuario) {
        return categoriaDAO.findByCreador(usuario);
    }

    public List<Categoria> obtenerTodas(Usuario usuario) {
        return categoriaDAO.findAll(usuario);
    }

    /** Devuelve el nombre recortado; IllegalArgumentException (400) si algo no cumple. */
    private String validar(CategoriaEntradaDTO entrada, Usuario usuario) {
        String nombre = entrada == null || entrada.getNombre() == null ? "" : entrada.getNombre().trim();
        if (nombre.codePointCount(0, nombre.length()) < NOMBRE_MIN
                || nombre.codePointCount(0, nombre.length()) > NOMBRE_MAX) {
            throw new IllegalArgumentException(
                    textosService.texto("categoria.nombre.longitud", usuario, NOMBRE_MIN, NOMBRE_MAX));
        }
        String icono = entrada.getIcono();
        if (icono != null && (icono.isEmpty() || icono.codePointCount(0, icono.length()) > ICONO_MAX)) {
            throw new IllegalArgumentException(
                    textosService.texto("categoria.icono.longitud", usuario, ICONO_MAX));
        }
        return nombre;
    }

    /** El usuario primero, como todo lo que escribe; 404 si ya no está (una baja). */
    private void bloquear(Usuario usuario) {
        if (!usuarioDAO.bloquear(usuario.getUsuarioId())) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
    }

    private void comprobarNombreLibre(Usuario creador, String nombre, int excluirId) {
        if (categoriaDAO.existeNombre(creador, nombre, excluirId)) {
            throw new ConflictoException(textosService.texto("categoria.nombre.repetido", creador));
        }
    }
}
