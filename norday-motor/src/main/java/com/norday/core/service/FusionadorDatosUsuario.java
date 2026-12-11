package com.norday.core.service;

import com.norday.core.model.Usuario;

/**
 * Contrato para que cada módulo pase sus datos de una cuenta de invitado a la
 * cuenta que ya existe con el correo con que el invitado quiere guardarse
 * (T-213, «juntar»). Como con {@link LimpiadorDatosUsuario}, el motor no sabe
 * qué tablas tiene cada dominio: recolecta todas las implementaciones y las
 * invoca, y después borra al invitado con {@code eliminarCuenta}, que se lleva
 * lo que no se haya pasado.
 *
 * Cada módulo que guarde datos colgando de Usuario aporta su limpiador, su
 * exportador y su fusionador. Las reglas (qué se mueve, qué se suma y qué se
 * queda de la cuenta) están en docs/funcionamiento/cuenta-invitado.md,
 * «Juntar». Se llama con las dos filas de usuario ya bloqueadas, dentro de la
 * transacción de {@code UsuarioService.juntarInvitado}.
 */
public interface FusionadorDatosUsuario {

    /** Pasa a {@code destino} lo que deba pasar de {@code invitado}. */
    void fusionar(Usuario invitado, Usuario destino);
}
