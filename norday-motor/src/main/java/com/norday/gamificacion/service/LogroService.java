package com.norday.gamificacion.service;

import com.norday.core.model.AppNorday;
import com.norday.core.model.UsoApp;
import com.norday.core.model.Usuario;
import com.norday.core.service.UsoAppService;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.model.UsuarioLogro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.repository.IUsuarioLogroDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class LogroService {

    @Autowired
    private ILogroDAO logroDAO;

    @Autowired
    private IUsuarioLogroDAO usuarioLogroDAO;

    @Autowired
    private UsuarioMonedaService usuarioMonedaService;

    @Autowired
    private UsoAppService usoAppService;

    public List<Logro> catalogoActivo() {
        return logroDAO.findActivos();
    }

    /**
     * Catálogo visible para una app: lo compartido más lo suyo.
     *
     * Sin [appId] devuelve el catálogo entero, que es lo que hacía antes de
     * que existiera el alcance. Así una app que todavía no manda la cabecera
     * —la que está en test cerrado— sigue viendo lo mismo que veía.
     */
    public List<Logro> catalogoActivo(String appId) {
        return catalogoActivo(appId, false);
    }

    /**
     * Con [todos] devuelve el catálogo entero de logros activos, de cualquier
     * app, e ignora [appId] (T-087: el core nuevo pide los logros de las demás
     * apps para mostrarlos). Sin [todos], lo de siempre: el de [appId].
     */
    public List<Logro> catalogoActivo(String appId, boolean todos) {
        if (todos) {
            return catalogoActivo();
        }
        if (appId == null || appId.isBlank()) {
            return catalogoActivo();
        }
        return logroDAO.findActivosParaApp(appId);
    }

    /**
     * Catálogo de un usuario: lo compartido más lo de las apps que usa
     * (usuario_app). Sin ninguna fila (no debería pasar tras la V47) recibe
     * lo compartido y lo de {@code habitos}, la app de siempre.
     */
    public List<Logro> catalogoActivoDeUsuario(int usuarioId) {
        List<String> apps = usoAppService.appsDe(usuarioId).stream()
                .map(UsoApp::getApp).toList();
        if (apps.isEmpty()) {
            apps = List.of(AppNorday.HABITOS);
        }
        return logroDAO.findActivosParaApps(apps);
    }

    public Logro buscarPorCodigo(String codigo) {
        return logroDAO.findByCodigo(codigo);
    }

    public List<UsuarioLogro> logrosDeUsuario(Usuario usuario) {
        return usuarioLogroDAO.findByUsuario(usuario);
    }

    /**
     * Los códigos de sus logros, del primero al último. Para comparar «antes y
     * después» sin traer los logros enteros (que se cargan uno a uno).
     */
    public List<String> codigosDeUsuario(int usuarioId) {
        return usuarioLogroDAO.findCodigos(usuarioId);
    }

    /**
     * Otorga el logro con ese código si el usuario aún no lo tiene.
     * Devuelve true solo si se ha otorgado ahora (false si ya lo tenía o si
     * el código no existe en el catálogo).
     */
    public boolean otorgarSiNoTiene(Usuario usuario, String codigo) {
        Logro logro = buscarPorCodigo(codigo);
        if (logro != null) {
            return otorgarLogro(usuario, logro.getLogroId());
        }
        return false;
    }

    public boolean otorgarLogro(Usuario usuario, int logroId) {
        if (usuarioLogroDAO.existePorUsuarioYLogro(usuario.getUsuarioId(), logroId)) {
            return false; // Ya lo tiene, no se duplica
        }

        Logro logro = logroDAO.findById(logroId);
        if (logro == null || !logro.isActivo()) {
            return false;
        }

        UsuarioLogro usuarioLogro = new UsuarioLogro(usuario, logro);
        usuarioLogroDAO.save(usuarioLogro);

        usuarioMonedaService.registrarMovimiento(
                usuario, logro.getPuntos(), "LOGRO", logroId,
                "Logro conseguido: " + logro.getNombre()
        );

        return true;
    }


}