package com.norday.enfoque.service;

import com.norday.core.exception.ConflictoException;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.TextosService;
import com.norday.enfoque.model.EtiquetaEnfoque;
import com.norday.enfoque.model.dto.PeticionEtiquetaDTO;
import com.norday.enfoque.repository.IEtiquetaEnfoqueDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/**
 * Las etiquetas propias de Norday Focus (T-216a): crearlas, cambiarlas y
 * archivarlas. Todo lo que escribe bloquea primero al usuario, como el resto
 * del módulo: así dos móviles a la vez no pasan los dos la comprobación del
 * nombre o del máximo.
 *
 * Borrar es archivar: la etiqueta sale de la lista, pero las sesiones que la
 * llevan la conservan. Un nombre archivado se puede volver a crear.
 */
@Service
public class EtiquetaEnfoqueService {

    /** Lo que puede tener un usuario sin archivar. */
    public static final int MAXIMO_ACTIVAS = 12;

    /** Los colores de la paleta de la app; la app los pinta con la identidad. */
    public static final Set<String> COLORES = Set.of("lavanda", "menta", "coral", "sol", "cielo", "rosa");

    @Autowired
    private IEtiquetaEnfoqueDAO etiquetaDAO;

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private TextosService textosService;

    @Autowired
    private RelojEnfoque reloj;

    /** Las no archivadas del usuario, por orden y por id. */
    @Transactional(readOnly = true)
    public List<EtiquetaEnfoque> lista(Usuario usuario) {
        return etiquetaDAO.activas(usuario.getUsuarioId());
    }

    /** 201 con la nueva; 409 si el nombre ya existe; 400 si no cumple o ya hay doce. */
    @Transactional
    public EtiquetaEnfoque crear(Usuario usuario, PeticionEtiquetaDTO dto) {
        bloquear(usuario);
        String nombre = nombreValido(dto == null ? null : dto.nombre(), usuario);
        String color = colorValido(dto == null ? null : dto.color(), usuario);
        int usuarioId = usuario.getUsuarioId();
        if (etiquetaDAO.existeNombre(usuarioId, nombre, 0)) {
            throw new ConflictoException(textosService.texto("enfoque.etiqueta.nombre.repetido", usuario));
        }
        if (etiquetaDAO.contarActivas(usuarioId) >= MAXIMO_ACTIVAS) {
            throw invalida("enfoque.etiqueta.maximo", usuario, MAXIMO_ACTIVAS);
        }
        EtiquetaEnfoque etiqueta = new EtiquetaEnfoque();
        etiqueta.setUsuario(usuario);
        etiqueta.setNombre(nombre);
        etiqueta.setColor(color);
        etiqueta.setOrden(etiquetaDAO.ordenMaximo(usuarioId) + 1);
        etiqueta.setArchivada(false);
        etiqueta.setCreadaEn(LocalDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        return etiquetaDAO.guardar(etiqueta);
    }

    /**
     * Cambia el nombre, el color o el orden; un {@code null} es «sin cambio».
     * 404 si no es suya o está archivada; 409 si el nombre nuevo ya existe.
     */
    @Transactional
    public EtiquetaEnfoque cambiar(Usuario usuario, int id, PeticionEtiquetaDTO dto) {
        bloquear(usuario);
        EtiquetaEnfoque etiqueta = activaDelUsuario(usuario, id);
        if (dto == null) {
            return etiqueta;
        }
        if (dto.nombre() != null) {
            String nombre = nombreValido(dto.nombre(), usuario);
            if (etiquetaDAO.existeNombre(usuario.getUsuarioId(), nombre, id)) {
                throw new ConflictoException(textosService.texto("enfoque.etiqueta.nombre.repetido", usuario));
            }
            etiqueta.setNombre(nombre);
        }
        if (dto.color() != null) {
            etiqueta.setColor(colorValido(dto.color(), usuario));
        }
        if (dto.orden() != null) {
            if (dto.orden() < 0) {
                throw invalida("enfoque.etiqueta.orden", usuario);
            }
            etiqueta.setOrden(dto.orden());
        }
        return etiquetaDAO.guardar(etiqueta);
    }

    /** Archiva (204); 404 si no es suya o ya estaba archivada. */
    @Transactional
    public void archivar(Usuario usuario, int id) {
        bloquear(usuario);
        EtiquetaEnfoque etiqueta = activaDelUsuario(usuario, id);
        etiqueta.setArchivada(true);
        etiquetaDAO.guardar(etiqueta);
    }

    /**
     * La etiqueta que puede llevar una sesión nueva: la del usuario y sin
     * archivar; null si no lo es (la sesión se guarda sin etiqueta: nunca se
     * pierde una sesión por eso). Se llama con el usuario ya bloqueado, dentro
     * del alta de la sesión.
     */
    EtiquetaEnfoque paraSesion(Usuario usuario, Long id) {
        if (id == null || id <= 0 || id > Integer.MAX_VALUE) {
            return null;
        }
        EtiquetaEnfoque etiqueta = etiquetaDAO.findDelUsuario(usuario.getUsuarioId(), id.intValue());
        return etiqueta == null || etiqueta.isArchivada() ? null : etiqueta;
    }

    private void bloquear(Usuario usuario) {
        if (!usuarioDAO.bloquear(usuario.getUsuarioId())) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
    }

    private EtiquetaEnfoque activaDelUsuario(Usuario usuario, int id) {
        EtiquetaEnfoque etiqueta = etiquetaDAO.findDelUsuario(usuario.getUsuarioId(), id);
        if (etiqueta == null || etiqueta.isArchivada()) {
            throw new RecursoNoEncontradoException(textosService.texto("enfoque.etiqueta.no.existe", usuario));
        }
        return etiqueta;
    }

    private String nombreValido(String nombre, Usuario usuario) {
        String limpio = nombre == null ? "" : nombre.strip();
        if (limpio.isEmpty() || limpio.codePointCount(0, limpio.length()) > EtiquetaEnfoque.LONGITUD_NOMBRE) {
            throw invalida("enfoque.etiqueta.nombre", usuario, EtiquetaEnfoque.LONGITUD_NOMBRE);
        }
        return limpio;
    }

    private String colorValido(String color, Usuario usuario) {
        String limpio = color == null ? "" : color.strip();
        if (!COLORES.contains(limpio)) {
            throw invalida("enfoque.etiqueta.color", usuario);
        }
        return limpio;
    }

    private SesionInvalidaException invalida(String clave, Usuario usuario, Object... args) {
        return new SesionInvalidaException(textosService.texto(clave, usuario, args));
    }
}
