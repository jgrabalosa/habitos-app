package com.norday.core.repository;

import com.norday.core.model.Usuario;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface IUsuarioDAO {

    void save(Usuario usuario);
    Usuario findById(int id);
    Usuario findByEmail(String email);
    Usuario findByUsername(String username);
    List<Usuario> findAll();
    void update(Usuario usuario);

    /** Actualiza solo la columna ultimo_acceso, sin cargar la entidad. */
    void actualizarUltimoAcceso(int usuarioId, LocalDateTime ahora);

    /**
     * Bloquea la fila del usuario hasta el final de la transacción en curso:
     * otra transacción que pida el mismo bloqueo espera a que esta termine.
     * Para lo que lee "antes" y "después" de algo del usuario entero (su
     * saldo, sus logros) y no puede dejar que otra operación se cuele en
     * medio. Quien bloquee también algo que cuelga del usuario, lo bloquea
     * después del usuario, nunca antes.
     *
     * Devuelve false si la fila ya no existe: por ejemplo, otra transacción
     * la ha borrado (la baja de la cuenta) mientras esta esperaba.
     */
    boolean bloquear(int usuarioId);

    /**
     * Bloquea al usuario (como {@link #bloquear}) y lo devuelve releído de la
     * base de datos, ya con el bloqueo: si ya estaba en la sesión (con
     * open-in-view el controlador lo ha leído antes), sus valores eran los de
     * antes de esperar, y guardarlo entero pisaría lo que otro confirmó
     * entretanto. null si la fila ya no existe; entonces la copia de la
     * sesión, si la había, se suelta para que nadie la guarde.
     */
    Usuario bloquearYReleer(int usuarioId);
    void delete(int id);

    /** La tanda de sesiones que vale, leída de la base de datos; null si no hay tal usuario. */
    Integer versionSesion(int usuarioId);

    /** Sube la tanda de sesiones: un UPDATE de esa columna, que {@link #update} no toca nunca. */
    void subirVersionSesion(int usuarioId);

    /**
     * La columna de transición usuario.fcm_token de esos usuarios, por id;
     * quien la tiene a null no aparece.
     */
    Map<Integer, String> fcmTokensDe(Collection<Integer> usuarioIds);

    /**
     * Los usuario_id de las cuentas de invitado cuyo último uso es anterior a
     * {@code limite}, siendo el último uso ultimo_acceso o, si es nulo,
     * fecha_registro. Del más antiguo al más reciente, como mucho {@code maximo}.
     */
    List<Integer> idsInvitadosSinAbrirDesde(LocalDateTime limite, int maximo);

    /** Pone a null usuario.fcm_token de todo usuario que no sea ese y tenga ese token. */
    void quitarFcmTokenDeOtros(int usuarioId, String fcmToken);
}