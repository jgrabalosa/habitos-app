package com.norday.core.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "usuario_id")
    private int usuarioId;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(min = 2, max = 100, message = "El nombre debe tener entre 2 y 100 caracteres")
    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @NotBlank(message = "El username es obligatorio")
    @Size(min = 3, max = 50, message = "El username debe tener entre 3 y 50 caracteres")
    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @NotBlank(message = "El email es obligatorio")
    @Email(message = "El email no tiene un formato válido")
    @Column(name = "email", nullable = false, unique = true, length = 150)
    private String email;

    // WRITE_ONLY, no @JsonIgnore: el registro y el login SÍ envían la
    // contraseña en el body y hay que poder deserializarla. Lo que no debe
    // ocurrir nunca es que salga en una respuesta.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 6, message = "La contraseña debe tener al menos 6 caracteres")
    @Column(name = "contrasena", nullable = false, length = 255)
    private String contrasena;

    // READ_ONLY: sale en las respuestas, pero no se acepta en un cuerpo. Un alta
    // que dijera «GOOGLE» dejaba una cuenta en la que nadie podía entrar.
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Column(name = "proveedor_auth", nullable = false, length = 20)
    private String proveedorAuth = "LOCAL";

    /** Valor de proveedor_auth de una cuenta de invitado (ver cuenta-invitado.md). */
    public static final String PROVEEDOR_INVITADO = "INVITADO";

    // Hash BCrypt del secreto con el que un invitado vuelve a entrar. Solo lo
    // tienen las cuentas INVITADO. @JsonIgnore: nunca sale en una respuesta ni
    // en la exportación.
    @JsonIgnore
    @Column(name = "secreto_invitado", length = 100)
    private String secretoInvitado;

    // Columna de transición: el token de Norday Habits, que la sigue
    // escribiendo DispositivoService para poder volver al jar anterior. La
    // fuente de verdad es usuario_dispositivo, un token por app; esta solo
    // se lee como reserva de Habits cuando no hay fila (DispositivoService).
    // WRITE_ONLY: nunca sale en una respuesta.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "fcm_token", length = LONGITUD_MAXIMA_FCM_TOKEN)
    private String fcmToken;

    /** La de la columna usuario.fcm_token; la tabla usuario_dispositivo admite más. */
    public static final int LONGITUD_MAXIMA_FCM_TOKEN = 255;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;

    // Preferencias. Idioma y zona son independientes a propósito: un brasileño
    // y un portugués hablan lo mismo y están a cuatro horas.
    // columnDefinition con DEFAULT: así ddl-auto=update puede añadir la
    // columna NOT NULL aunque la tabla ya tuviera filas.
    @Column(name = "idioma", nullable = false, length = 10,
            columnDefinition = "varchar(10) default 'es'")
    private String idioma = IDIOMA_POR_DEFECTO;

    @Column(name = "zona_horaria", nullable = false, length = 64,
            columnDefinition = "varchar(64) default 'Europe/Madrid'")
    private String zonaHoraria = ZONA_POR_DEFECTO;

    // Avisos de la app (los que manda la propia app, no los recordatorios que
    // el usuario pone a algo suyo). Encendido por defecto; se apaga en Perfil.
    // @JsonIgnore: solo cambia por el endpoint de preferencias, nunca por el
    // JSON de registro o de perfil.
    @JsonIgnore
    @Column(name = "avisos_app", nullable = false,
            columnDefinition = "boolean default true")
    private boolean avisosApp = true;

    // Medición de marketing. Solo los escriben los servicios de origen y de
    // último acceso; nunca el cliente por JSON. Todo nullable.
    @JsonIgnore
    @Column(name = "utm_source", length = 100)
    private String utmSource;

    @JsonIgnore
    @Column(name = "utm_medium", length = 100)
    private String utmMedium;

    @JsonIgnore
    @Column(name = "utm_campaign", length = 100)
    private String utmCampaign;

    @JsonIgnore
    @Column(name = "referrer_crudo", length = 500)
    private String referrerCrudo;

    @JsonIgnore
    @Column(name = "referrer_fecha")
    private LocalDateTime referrerFecha;

    @JsonIgnore
    @Column(name = "ultimo_acceso")
    private LocalDateTime ultimoAcceso;

    // La tanda de sesiones que vale (ver SesionService). Aquí solo se lee:
    // updatable = false para que guardar al usuario entero, desde una copia
    // vieja, no reabra las sesiones que otro acaba de cerrar.
    @JsonIgnore
    @Column(name = "version_sesion", nullable = false, insertable = false, updatable = false,
            columnDefinition = "integer default 0")
    private int versionSesion;

    public static final String IDIOMA_POR_DEFECTO = "es";
    public static final String ZONA_POR_DEFECTO = "Europe/Madrid";

    // Constructor vacío — obligatorio para JPA
    public Usuario() {}

    // Constructor con parámetros
    public Usuario(String nombre, String username, String email, String contrasena) {
        this.nombre = nombre;
        this.username = username;
        this.email = email;
        this.contrasena = contrasena;
        this.fechaRegistro = LocalDateTime.now(ZoneOffset.UTC);
    }

    public int getUsuarioId() { return usuarioId; }
    public void setUsuarioId(int usuarioId) { this.usuarioId = usuarioId; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getContrasena() { return contrasena; }
    public void setContrasena(String contrasena) { this.contrasena = contrasena; }

    public String getProveedorAuth() { return proveedorAuth; }
    public void setProveedorAuth(String proveedorAuth) { this.proveedorAuth = proveedorAuth; }

    public String getSecretoInvitado() { return secretoInvitado; }
    public void setSecretoInvitado(String secretoInvitado) { this.secretoInvitado = secretoInvitado; }

    public String getFcmToken() { return fcmToken; }
    public void setFcmToken(String fcmToken) { this.fcmToken = fcmToken; }

    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    public String getIdioma() { return idioma; }
    public void setIdioma(String idioma) { this.idioma = idioma; }

    public String getZonaHoraria() { return zonaHoraria; }
    public void setZonaHoraria(String zonaHoraria) { this.zonaHoraria = zonaHoraria; }

    public boolean isAvisosApp() { return avisosApp; }
    public void setAvisosApp(boolean avisosApp) { this.avisosApp = avisosApp; }

    public String getUtmSource() { return utmSource; }
    public void setUtmSource(String utmSource) { this.utmSource = utmSource; }

    public String getUtmMedium() { return utmMedium; }
    public void setUtmMedium(String utmMedium) { this.utmMedium = utmMedium; }

    public String getUtmCampaign() { return utmCampaign; }
    public void setUtmCampaign(String utmCampaign) { this.utmCampaign = utmCampaign; }

    public String getReferrerCrudo() { return referrerCrudo; }
    public void setReferrerCrudo(String referrerCrudo) { this.referrerCrudo = referrerCrudo; }

    public LocalDateTime getReferrerFecha() { return referrerFecha; }
    public void setReferrerFecha(LocalDateTime referrerFecha) { this.referrerFecha = referrerFecha; }

    public LocalDateTime getUltimoAcceso() { return ultimoAcceso; }
    public void setUltimoAcceso(LocalDateTime ultimoAcceso) { this.ultimoAcceso = ultimoAcceso; }

    @Override
    public String toString() {
        return "Usuario{usuarioId=" + usuarioId + ", username='" + username + "', email='" + email + "'}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Usuario usuario = (Usuario) o;
        return usuarioId == usuario.usuarioId;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(usuarioId);
    }
}