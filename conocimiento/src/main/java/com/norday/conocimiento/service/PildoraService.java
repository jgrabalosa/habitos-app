package com.norday.conocimiento.service;

import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.FiltroColeccion;
import com.norday.conocimiento.model.MotivosConocimiento;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.dto.FuenteDTO;
import com.norday.conocimiento.model.dto.PildoraDetalleDTO;
import com.norday.conocimiento.model.dto.PildoraResumenDTO;
import com.norday.conocimiento.model.dto.PrimeraDTO;
import com.norday.conocimiento.model.dto.PrimerasDTO;
import com.norday.conocimiento.model.dto.RetoDTO;
import com.norday.conocimiento.model.dto.TarjetaDTO;
import com.norday.conocimiento.repository.IContenidoPildoraDAO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRetoDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PildoraService {

    /** Afinidad que da querer leer una píldora (el match a la derecha), la primera vez. */
    private static final double AFINIDAD_COLA = 1;

    /** Guardar es la señal fuerte: el usuario dice que quiere volver a esto. */
    private static final double AFINIDAD_GUARDAR = 5;

    /** Portadas que se ofrecen para elegir la primera píldora. */
    private static final int MAX_PRIMERAS = 3;

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IContenidoPildoraDAO contenidoDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private IRetoDAO retoDAO;
    @Autowired private PreferenciaCategoriaService preferenciaCategoriaService;
    @Autowired private SubtemasService subtemasService;
    @Autowired private BandejaService bandejaService;
    @Autowired private InterruptorRetos retos;
    @Autowired private ResumenPildoraService resumenService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private TextosService textosService;

    /**
     * Abre una píldora: el único punto por el que sale el contenido, y donde
     * actúan el candado y el freno. Una que ya ha leído se abre siempre, aunque
     * se haya retirado. No escribe nada: ni paga, ni programa, ni la da por
     * vista; eso es terminar la lectura (LecturaService).
     */
    @Transactional(readOnly = true)
    public PildoraDetalleDTO abrir(Usuario usuario, int pildoraId) {
        int usuarioId = usuario.getUsuarioId();
        Pildora pildora = pildoraDAO.findById(pildoraId);
        boolean leida = pildora != null && lecturaDAO.findPrimeraDe(usuarioId, pildoraId) != null;
        if (pildora == null || !pildora.isActiva() && !leida) {
            throw noEncontrada(usuario);
        }
        if (!leida) {
            UsuarioPildora fila = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildoraId);
            // La que tiene «por leer» ya es suya: no se le cierra.
            if (fila == null || fila.getEstado() != EstadoPildora.EN_COLA) {
                comprobarNivel(usuario, pildora);
            }
            BandejaService.Estado bandeja = bandejaService.estado(usuario);
            if (bandeja.faltan() > 0) {
                throw new ConflictoConocimientoException(MotivosConocimiento.BANDEJA_LLENA,
                        textosService.texto("conocimiento.bandeja.llena", usuario, bandeja.faltan()),
                        Map.of("pendientes", bandeja.atrasados(),
                                "limite", ParametrosConocimiento.LIMITE_ATRASADOS,
                                "faltan", bandeja.faltan()));
            }
        }
        Reto inmediato = !retos.activos()
                || respuestaDAO.findPildorasConInmediatoContestado(usuarioId).contains(pildoraId)
                ? null : retoDAO.findInmediatoActivo(pildoraId);
        return PildoraDetalleDTO.de(resumenService.resumen(usuario, pildora), pildora,
                contenidoDAO.findTarjetas(pildoraId).stream().map(TarjetaDTO::de).toList(),
                contenidoDAO.findFuentes(pildoraId).stream().map(f -> FuenteDTO.de(f.getFuente())).toList(),
                contenidoDAO.findAutores(pildoraId).stream().map(PildoraAutor::getNombre).toList(),
                leida, RetoDTO.de(inmediato));
    }

    /** El dibujo de la portada, que se ve antes de abrirla (el match y Hoy); null si no tiene. */
    public String portadaSvg(int pildoraId) {
        return contenidoDAO.findPortadaSvg(pildoraId);
    }

    /**
     * Las portadas entre las que elige su primera píldora quien entra por primera
     * vez: la primera nueva de nivel 1 de cada rama en QUIERE (el mismo criterio y
     * orden que el match y Hoy), tres como mucho. Solo lee.
     */
    @Transactional(readOnly = true)
    public PrimerasDTO primeras(Usuario usuario) {
        List<Pildora> nuevas = pildoraDAO.findNuevasDeNivelUno(usuario.getUsuarioId(), Integer.MAX_VALUE);
        Map<Integer, Integer> ramaDe = new HashMap<>();
        for (PildoraCategoria principal : pildoraDAO.findPrincipales(
                nuevas.stream().map(Pildora::getPildoraId).toList())) {
            ramaDe.put(principal.getPildora().getPildoraId(), principal.getCategoria().getCategoriaId());
        }
        // Llegan por el orden de la rama: la primera de cada una es la que se queda.
        Map<Integer, Pildora> primeraDeRama = new LinkedHashMap<>();
        for (Pildora pildora : nuevas) {
            Integer rama = ramaDe.get(pildora.getPildoraId());
            if (rama != null) {
                primeraDeRama.putIfAbsent(rama, pildora);
            }
        }
        List<Pildora> elegidas = primeraDeRama.values().stream().limit(MAX_PRIMERAS).toList();
        List<PrimeraDTO> primeras = new ArrayList<>();
        for (PildoraResumenDTO resumen : resumenService.resumenes(usuario, elegidas)) {
            primeras.add(new PrimeraDTO(resumen, portadaSvg(resumen.id())));
        }
        return new PrimerasDTO(primeras);
    }

    private void comprobarNivel(Usuario usuario, Pildora pildora) {
        int faltan = subtemasService.faltanPara(usuario, pildora);
        if (faltan > 0) {
            throw new ConflictoConocimientoException(MotivosConocimiento.NIVEL_CERRADO,
                    textosService.texto("conocimiento.nivel.cerrado", usuario, faltan), Map.of("faltan", faltan));
        }
    }

    /** La consigue: pasa a «por leer». Repetirlo, o hacerlo con una ya leída, no cambia nada. */
    @Transactional
    public void ponerEnCola(Usuario usuario, int pildoraId) {
        bloquear(usuario);
        Pildora pildora = activa(usuario, pildoraId);
        UsuarioPildora fila = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildoraId);
        if (fila != null && (fila.getEstado() == EstadoPildora.EN_COLA || fila.getEstado() == EstadoPildora.LEIDA)
                || lecturaDAO.findPrimeraDe(usuario.getUsuarioId(), pildoraId) != null) {
            return;
        }
        comprobarNivel(usuario, pildora);
        LocalDateTime ahora = reloj.ahoraUtc();
        if (fila == null) {
            usuarioPildoraDAO.save(new UsuarioPildora(usuario, pildora, EstadoPildora.EN_COLA, 0, ahora));
        } else {
            fila.setEstado(EstadoPildora.EN_COLA);
            fila.setFechaUltimaInteraccion(ahora);
            usuarioPildoraDAO.update(fila);
        }
        sumarAfinidadCategoriaPrincipal(usuario, pildoraId, AFINIDAD_COLA);
    }

    /**
     * Fuera de «Para leer»: cuenta como un descarte, así que vuelve al match
     * más adelante. Si no estaba en la cola, no hace nada.
     */
    @Transactional
    public void quitarDeCola(Usuario usuario, int pildoraId) {
        bloquear(usuario);
        UsuarioPildora fila = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildoraId);
        if (fila == null || fila.getEstado() != EstadoPildora.EN_COLA) {
            return;
        }
        fila.setEstado(EstadoPildora.DESCARTADA);
        fila.setNumDescartes(fila.getNumDescartes() + 1);
        fila.setFechaUltimaInteraccion(reloj.ahoraUtc());
        usuarioPildoraDAO.update(fila);
    }

    @Transactional(readOnly = true)
    public List<PildoraResumenDTO> cola(Usuario usuario) {
        return resumenService.resumenes(usuario, usuarioPildoraDAO.findCola(usuario.getUsuarioId()).stream()
                .map(UsuarioPildora::getPildora).toList());
    }

    /**
     * El usuario aparta una píldora sin leerla. No toca la afinidad: es una
     * señal demasiado débil — puede no apetecerle ahora y sí mañana.
     */
    @Transactional
    public void descartar(Usuario usuario, int pildoraId) {
        bloquear(usuario);
        Pildora pildora = activa(usuario, pildoraId);
        LocalDateTime ahora = reloj.ahoraUtc();
        UsuarioPildora interaccion = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildoraId);
        if (interaccion == null) {
            usuarioPildoraDAO.save(
                    new UsuarioPildora(usuario, pildora, EstadoPildora.DESCARTADA, 1, ahora));
            return;
        }
        // Lo ya leído o «por leer» no se aparta. Silencio en vez de excepción: el
        // cliente puede mandar un descarte tardío por una pulsación doble, y eso
        // no es un error que merezca romperle la pantalla.
        if (interaccion.getEstado() == EstadoPildora.EN_COLA || interaccion.getEstado() == EstadoPildora.LEIDA) {
            return;
        }
        interaccion.setEstado(EstadoPildora.DESCARTADA);
        interaccion.setNumDescartes(interaccion.getNumDescartes() + 1);
        interaccion.setFechaUltimaInteraccion(ahora);
        usuarioPildoraDAO.update(interaccion);
    }

    /** «Deshacer» un «No»: vuelve a ser una que aún no ha visto. Si no estaba apartada, no hace nada. */
    @Transactional
    public void deshacerDescarte(Usuario usuario, int pildoraId) {
        bloquear(usuario);
        UsuarioPildora fila = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildoraId);
        if (fila == null || fila.getEstado() != EstadoPildora.DESCARTADA) {
            return;
        }
        fila.setEstado(EstadoPildora.VISTA);
        fila.setNumDescartes(Math.max(0, fila.getNumDescartes() - 1));
        fila.setFechaUltimaInteraccion(reloj.ahoraUtc());
        usuarioPildoraDAO.update(fila);
    }

    /**
     * Marca o desmarca como guardada, la haya leído o no: el botón está en la
     * píldora desde el principio. Guardar una sin leer la deja «por leer»: si la
     * quiere guardada, la quiere. Desmarcar no resta afinidad: lo
     * ganado no se retira, solo deja de sumar.
     */
    @Transactional
    public void guardar(Usuario usuario, int pildoraId, boolean guardar) {
        bloquear(usuario);
        UsuarioPildora fila = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildoraId);
        if (fila != null && fila.isGuardada() == guardar || fila == null && !guardar) {
            return;
        }
        if (fila == null) {
            Pildora pildora = activa(usuario, pildoraId);
            fila = new UsuarioPildora(usuario, pildora, estadoAlGuardar(usuario, pildora), 0, reloj.ahoraUtc());
            fila.setGuardada(true);
            usuarioPildoraDAO.save(fila);
        } else {
            fila.setGuardada(guardar);
            // «Por leer», la fecha es su puesto: guardarla no la mueve.
            if (fila.getEstado() != EstadoPildora.EN_COLA) {
                fila.setFechaUltimaInteraccion(reloj.ahoraUtc());
            }
            if (guardar && fila.getEstado() != EstadoPildora.EN_COLA && fila.getEstado() != EstadoPildora.LEIDA) {
                fila.setEstado(estadoAlGuardar(usuario, fila.getPildora()));
            }
            usuarioPildoraDAO.update(fila);
        }
        if (guardar) {
            sumarAfinidadCategoriaPrincipal(usuario, pildoraId, AFINIDAD_GUARDAR);
        }
    }

    /** Por leer, salvo que ya la haya leído (sin fila que lo diga) o que su nivel no esté abierto. */
    private EstadoPildora estadoAlGuardar(Usuario usuario, Pildora pildora) {
        return lecturaDAO.findPrimeraDe(usuario.getUsuarioId(), pildora.getPildoraId()) == null
                && subtemasService.faltanPara(usuario, pildora) == 0 ? EstadoPildora.EN_COLA : EstadoPildora.VISTA;
    }

    /** La biblioteca. {@code estado}: LEIDA, GUARDADA, o vacío para las dos. */
    @Transactional(readOnly = true)
    public List<PildoraResumenDTO> obtenerColeccion(Usuario usuario, Integer categoriaId, String estado) {
        FiltroColeccion filtro = null;
        if (estado != null && !estado.isBlank()) {
            try {
                filtro = FiltroColeccion.valueOf(estado.trim());
            } catch (IllegalArgumentException e) {
                throw new PeticionConocimientoException(MotivosConocimiento.PETICION_INVALIDA,
                        textosService.texto("conocimiento.coleccion.estado", usuario));
            }
        }
        return resumenService.resumenes(usuario, usuarioPildoraDAO.findParaColeccion(usuario, categoriaId, filtro)
                .stream().map(UsuarioPildora::getPildora).toList());
    }

    /** Dos toques a la vez no crean dos filas del mismo par usuario-píldora. */
    private void bloquear(Usuario usuario) {
        if (!usuarioDAO.bloquear(usuario.getUsuarioId())) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.usuario.no.encontrado", usuario));
        }
    }

    private Pildora activa(Usuario usuario, int pildoraId) {
        Pildora pildora = pildoraDAO.findById(pildoraId);
        if (pildora == null || !pildora.isActiva()) {
            throw noEncontrada(usuario);
        }
        return pildora;
    }

    private RecursoNoEncontradoException noEncontrada(Usuario usuario) {
        return new RecursoNoEncontradoException(textosService.texto("conocimiento.pildora.no.encontrada", usuario));
    }

    private void sumarAfinidadCategoriaPrincipal(Usuario usuario, int pildoraId, double delta) {
        PildoraCategoria principal = pildoraDAO.findCategoriaPrincipal(pildoraId);
        if (principal == null) {
            return; // píldora sin principal marcada: no hay a quién sumarle
        }
        preferenciaCategoriaService.sumarAfinidad(
                usuario, principal.getCategoria().getCategoriaId(), delta);
    }
}
