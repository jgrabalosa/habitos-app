package com.norday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.norday.core.service.CorreoBienvenidaService;
import com.norday.core.service.FusionadorDatosUsuario;
import com.norday.core.service.LimpiadorDatosUsuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Juntar un invitado con la cuenta que ya existe con ese correo (T-213): todo
 * lo del invitado pasa a la cuenta con las reglas de
 * docs/funcionamiento/cuenta-invitado.md, «Juntar», y el invitado se borra.
 * Cada test usa su IP en X-Forwarded-For por el RateLimitFilter.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class JuntarInvitadoTest {

    private static final String SECRETO = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP_-0123456789".substring(0, 43);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private List<LimpiadorDatosUsuario> limpiadores;

    @Autowired
    private List<FusionadorDatosUsuario> fusionadores;

    @PersistenceContext
    private EntityManager em;

    @MockitoBean
    private CorreoBienvenidaService correoBienvenida;

    private JsonNode cuerpo(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode crearInvitado(String ip) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/usuarios/invitado")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secreto\":\"" + SECRETO + "\"}"))
                .andReturn();
        assertEquals(201, r.getResponse().getStatus());
        return cuerpo(r);
    }

    /** Una cuenta de correo de verdad: un invitado convertido. */
    private int crearCuenta(String ip, String email) throws Exception {
        JsonNode s = crearInvitado(ip);
        int id = s.get("usuarioId").asInt();
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + id + "/convertir")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + s.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus());
        return id;
    }

    private MvcResult juntar(String ip, JsonNode sesion, int idUrl, String email, String contrasena) throws Exception {
        return mockMvc.perform(post("/api/usuarios/" + idUrl + "/juntar")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + sesion.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"" + contrasena + "\"}"))
                .andReturn();
    }

    private void sql(String sql, Object... pares) {
        var q = em.createNativeQuery(sql);
        for (int k = 0; k < pares.length; k += 2) {
            q.setParameter((String) pares[k], pares[k + 1]);
        }
        q.executeUpdate();
    }

    private long numero(String sql, Object... pares) {
        em.flush();
        var q = em.createNativeQuery(sql);
        for (int k = 0; k < pares.length; k += 2) {
            q.setParameter((String) pares[k], pares[k + 1]);
        }
        Object r = q.getSingleResult();
        return r == null ? 0 : ((Number) r).longValue();
    }

    private int id(String sql) {
        return ((Number) em.createNativeQuery(sql).setMaxResults(1).getSingleResult()).intValue();
    }

    private void producto(int usuario, int producto, int cantidad, boolean equipado) {
        sql("INSERT INTO usuario_producto (usuario_id, producto_id, cantidad, equipado, fecha_adquirido) "
                + "VALUES (:u, :p, :c, :e, now())", "u", usuario, "p", producto, "c", cantidad, "e", equipado);
    }

    private void sesion(int usuario, String inicio, int minutos) {
        sql("INSERT INTO sesion_enfoque (usuario_ref, clave, inicio_utc, duracion_seg, duracion_objetivo_min, "
                        + "estado, dia, aporte_estado, minutos_aportados, monedas_aportadas, xp_aportada, creado_en, "
                        + "premio_monedas, premio_xp, premio_tope) "
                        + "VALUES (:u, gen_random_uuid(), CAST(:i AS timestamp), :s, :m, 'COMPLETADA', "
                        + "CAST(CAST(:i AS timestamp) AS date), 'SIN_DESTINO', 0, 0, 0, now(), 0, 0, false)",
                "u", usuario, "i", inicio, "s", minutos * 60, "m", minutos);
    }

    private void xp(int usuario, int experiencia) {
        if (numero("SELECT count(*) FROM mascota WHERE usuario_id = :u", "u", usuario) == 0) {
            sql("INSERT INTO mascota (usuario_id, experiencia, comidas_dia) VALUES (:u, :x, 0)",
                    "u", usuario, "x", experiencia);
        } else {
            sql("UPDATE mascota SET experiencia = :x WHERE usuario_id = :u", "u", usuario, "x", experiencia);
        }
    }

    @Test
    void juntar_pasaLoDelInvitadoALaCuentaConSusReglas_yBorraAlInvitado() throws Exception {
        int cuenta = crearCuenta("10.213.0.1", "ana-juntar@example.com");
        JsonNode s = crearInvitado("10.213.0.1");
        int inv = s.get("usuarioId").asInt();
        em.flush();

        int consumible = id("SELECT producto_id FROM producto WHERE tipo = 'CONSUMIBLE' ORDER BY producto_id");
        int unicoDeLosDos = id("SELECT producto_id FROM producto WHERE tipo <> 'CONSUMIBLE' ORDER BY producto_id");
        int unicoSoloInvitado = id("SELECT producto_id FROM producto WHERE tipo <> 'CONSUMIBLE' "
                + "ORDER BY producto_id OFFSET 1");
        int logroDeLosDos = id("SELECT logro_id FROM logro ORDER BY logro_id");
        int logroSoloInvitado = id("SELECT logro_id FROM logro ORDER BY logro_id OFFSET 1");
        // Lo que crea el alta (regalos, identidad) no estorba: se parte de cero.
        for (int u : new int[] {cuenta, inv}) {
            sql("DELETE FROM usuario_equipado WHERE usuario_id = :u", "u", u);
            sql("DELETE FROM usuario_producto WHERE usuario_id = :u", "u", u);
            sql("DELETE FROM usuario_logro WHERE usuario_id = :u", "u", u);
            sql("DELETE FROM usuario_moneda WHERE usuario_id = :u", "u", u);
        }

        // La cuenta.
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) VALUES (:u, 100, 'PRUEBA', now())",
                "u", cuenta);
        sql("INSERT INTO usuario_logro (usuario_id, logro_id, fecha_conseguido) "
                + "VALUES (:u, :l, TIMESTAMP '2026-12-05 10:00')", "u", cuenta, "l", logroDeLosDos);
        producto(cuenta, consumible, 2, false);
        producto(cuenta, unicoDeLosDos, 1, true);
        sql("INSERT INTO comida_probada (usuario_id, producto_id, primera_vez, veces) "
                + "VALUES (:u, :p, TIMESTAMPTZ '2026-12-05 10:00+00', 2)", "u", cuenta, "p", consumible);
        xp(cuenta, 40);
        sesion(cuenta, "2026-12-10 09:00:00", 25);

        // El invitado.
        sql("INSERT INTO habito (nombre, frecuencia, meta, fecha_inicio, fecha_creacion, "
                + "recordatorio_activo, activo, propietario_id) "
                + "VALUES ('Leer', 'DIARIO', 1, current_date, now(), true, true, :u)", "u", inv);
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) VALUES (:u, 30, 'PRUEBA', now())",
                "u", inv);
        sql("INSERT INTO usuario_logro (usuario_id, logro_id, fecha_conseguido) "
                + "VALUES (:u, :l, TIMESTAMP '2026-12-01 10:00')", "u", inv, "l", logroDeLosDos);
        sql("INSERT INTO usuario_logro (usuario_id, logro_id, fecha_conseguido) "
                + "VALUES (:u, :l, TIMESTAMP '2026-12-02 10:00')", "u", inv, "l", logroSoloInvitado);
        producto(inv, consumible, 3, false);
        producto(inv, unicoDeLosDos, 1, false);
        producto(inv, unicoSoloInvitado, 1, true);
        sql("INSERT INTO comida_probada (usuario_id, producto_id, primera_vez, veces) "
                + "VALUES (:u, :p, TIMESTAMPTZ '2026-12-01 10:00+00', 1)", "u", inv, "p", consumible);
        xp(inv, 15);
        sesion(inv, "2026-12-10 09:10:00", 25); // se solapa con la de la cuenta
        sesion(inv, "2026-12-11 18:00:00", 25); // no

        MvcResult r = juntar("10.213.0.1", s, inv, "ana-juntar@example.com", "secreta");
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        JsonNode nueva = cuerpo(r);
        assertEquals(cuenta, nueva.get("usuarioId").asInt());
        assertNotEquals(s.get("token").asText(), nueva.get("token").asText());

        assertEquals(0, numero("SELECT count(*) FROM usuario WHERE usuario_id = :u", "u", inv));
        assertEquals(1, numero("SELECT count(*) FROM habito WHERE propietario_id = :u", "u", cuenta));
        assertEquals(130, numero("SELECT sum(cantidad) FROM usuario_moneda WHERE usuario_id = :u", "u", cuenta));
        assertEquals(2, numero("SELECT count(*) FROM usuario_logro WHERE usuario_id = :u", "u", cuenta));
        assertEquals(1, numero("SELECT count(*) FROM usuario_logro WHERE usuario_id = :u AND logro_id = :l "
                + "AND fecha_conseguido = TIMESTAMP '2026-12-01 10:00'", "u", cuenta, "l", logroDeLosDos),
                "en el logro de los dos, la fecha más antigua");
        assertEquals(5, numero("SELECT cantidad FROM usuario_producto WHERE usuario_id = :u AND producto_id = :p",
                "u", cuenta, "p", consumible), "lo que se gasta, sumado");
        assertEquals(1, numero("SELECT count(*) FROM usuario_producto WHERE usuario_id = :u AND producto_id = :p",
                "u", cuenta, "p", unicoDeLosDos), "lo único no se duplica");
        assertEquals(1, numero("SELECT count(*) FROM usuario_producto WHERE usuario_id = :u AND producto_id = :p "
                + "AND equipado = false", "u", cuenta, "p", unicoSoloInvitado), "lo nuevo llega sin poner");
        assertEquals(1, numero("SELECT count(*) FROM usuario_producto WHERE usuario_id = :u AND producto_id = :p "
                + "AND equipado = true", "u", cuenta, "p", unicoDeLosDos), "lo puesto de la cuenta, igual");
        assertEquals(3, numero("SELECT veces FROM comida_probada WHERE usuario_id = :u AND producto_id = :p",
                "u", cuenta, "p", consumible));
        assertEquals(1, numero("SELECT count(*) FROM comida_probada WHERE usuario_id = :u AND producto_id = :p "
                + "AND primera_vez = TIMESTAMPTZ '2026-12-01 10:00+00'", "u", cuenta, "p", consumible));
        assertEquals(55, numero("SELECT experiencia FROM mascota WHERE usuario_id = :u", "u", cuenta),
                "el Nori de la cuenta, con la experiencia sumada");
        assertEquals(2, numero("SELECT count(*) FROM sesion_enfoque WHERE usuario_ref = :u", "u", cuenta),
                "la sesión que se solapa se queda la de la cuenta");
        assertEquals(0, numero("SELECT count(*) FROM sesion_enfoque WHERE usuario_ref = :u", "u", inv));
        assertEquals(0, numero("SELECT count(*) FROM usuario_producto WHERE usuario_id = :u", "u", inv));
    }

    // ── Los regalos (D-125, F12) ─────────────────────────────────

    private int producto(String codigo) {
        return ((Number) em.createNativeQuery("SELECT producto_id FROM producto WHERE codigo = :c")
                .setParameter("c", codigo).getSingleResult()).intValue();
    }

    /** Elige identidad como en el onboarding, con un core que recibe la alfombra. */
    private void elegirIdentidad(String ip, JsonNode sesion, String codigo) throws Exception {
        int id = sesion.get("usuarioId").asInt();
        MvcResult r = mockMvc.perform(post("/api/gamificacion/identidad/elegir/" + id + "/" + producto(codigo))
                        .header("X-Forwarded-For", ip)
                        .header("X-Norday-Core", "0.69.0")
                        .header("Authorization", "Bearer " + sesion.get("token").asText()))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        em.flush();
    }

    /** Una cuenta que al empezar eligió {@code identidad} (null: no eligió ninguna). */
    private int crearCuentaConIdentidad(String ip, String email, String identidad) throws Exception {
        JsonNode s = crearInvitado(ip);
        if (identidad != null) {
            elegirIdentidad(ip, s, identidad);
        }
        int id = s.get("usuarioId").asInt();
        MvcResult r = mockMvc.perform(post("/api/usuarios/" + id + "/convertir")
                        .header("X-Forwarded-For", ip)
                        .header("Authorization", "Bearer " + s.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus());
        return id;
    }

    private long saldo(int usuario) {
        return numero("SELECT COALESCE(sum(cantidad), 0) FROM usuario_moneda WHERE usuario_id = :u", "u", usuario);
    }

    private long cuantos(int usuario, String codigoProducto) {
        return numero("SELECT COALESCE(sum(up.cantidad), 0) FROM usuario_producto up JOIN producto p "
                + "ON p.producto_id = up.producto_id WHERE up.usuario_id = :u AND p.codigo = :c",
                "u", usuario, "c", codigoProducto);
    }

    private boolean tieneProducto(int usuario, String codigoProducto) {
        return numero("SELECT count(*) FROM usuario_producto up JOIN producto p ON p.producto_id = up.producto_id "
                + "WHERE up.usuario_id = :u AND p.codigo = :c", "u", usuario, "c", codigoProducto) > 0;
    }

    private boolean tieneLogro(int usuario, String codigoLogro) {
        return numero("SELECT count(*) FROM usuario_logro ul JOIN logro l ON l.logro_id = ul.logro_id "
                + "WHERE ul.usuario_id = :u AND l.codigo = :c", "u", usuario, "c", codigoLogro) > 0;
    }

    @Test
    void juntar_losRegalosQueLaCuentaYaTuvoNoPasan_yLoCompradoSi() throws Exception {
        String ip = "10.213.0.20";
        int cuenta = crearCuentaConIdentidad(ip, "dulce-juntar@example.com", "TEMA_DULCE");
        JsonNode s = crearInvitado(ip);
        int inv = s.get("usuarioId").asInt();
        elegirIdentidad(ip, s, "TEMA_NEOTOKYO_PLUS");
        // El invitado, además, compra Profundidad (con su logro) y dos comidas
        // más de las de regalo; y gana 40 monedas.
        int profundidad = producto("TEMA_PROFUNDIDAD");
        int comida = producto("COMIDA_BASICA");
        producto(inv, profundidad, 1, false);
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, referencia_id, fecha) "
                + "VALUES (:u, -1250, 'COMPRA', :p, now())", "u", inv, "p", profundidad);
        sql("UPDATE usuario_producto SET cantidad = cantidad + 2 WHERE usuario_id = :u AND producto_id = :p",
                "u", inv, "p", comida);
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, referencia_id, fecha) "
                + "VALUES (:u, -20, 'COMPRA', :p, now())", "u", inv, "p", comida);
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) VALUES (:u, 1290, 'PRUEBA', now())",
                "u", inv);
        int logroProfundidad = ((Number) em.createNativeQuery(
                "SELECT logro_id FROM logro WHERE codigo = 'IDENTIDAD_PROFUNDIDAD'").getSingleResult()).intValue();
        sql("INSERT INTO usuario_logro (usuario_id, logro_id, fecha_conseguido) VALUES (:u, :l, now())",
                "u", inv, "l", logroProfundidad);
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, referencia_id, fecha) "
                + "VALUES (:u, 250, 'LOGRO', :l, now())", "u", inv, "l", logroProfundidad);
        long saldoCuenta = saldo(cuenta);
        long comidaCuenta = cuantos(cuenta, "COMIDA_BASICA");
        assertTrue(tieneLogro(inv, "IDENTIDAD_NEOTOKYO_PLUS"));
        assertEquals(3, cuantos(inv, "COMIDA_BASICA"));
        assertTrue(tieneProducto(inv, "OBJETO_ALFOMBRA_REDONDA"));

        // Lo que elegir identidad dejó en la sesión de Hibernate apunta al
        // invitado, que juntar borra: fuera antes.
        em.flush();
        em.clear();
        MvcResult r = juntar(ip, s, inv, "dulce-juntar@example.com", "secreta");
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());

        assertFalse(tieneProducto(cuenta, "TEMA_NEOTOKYO_PLUS"), "la identidad regalada no pasa");
        assertFalse(tieneLogro(cuenta, "IDENTIDAD_NEOTOKYO_PLUS"), "ni su logro");
        assertTrue(tieneProducto(cuenta, "TEMA_PROFUNDIDAD"), "la comprada, sí");
        assertTrue(tieneLogro(cuenta, "IDENTIDAD_PROFUNDIDAD"), "con su logro");
        assertEquals(1, numero("SELECT count(*) FROM usuario_producto up JOIN producto p "
                + "ON p.producto_id = up.producto_id WHERE up.usuario_id = :u AND p.categoria = 'Tema' "
                + "AND up.equipado = true", "u", cuenta), "la cuenta sigue con su identidad puesta");
        assertTrue(numero("SELECT count(*) FROM usuario_equipado ue JOIN usuario_producto up "
                + "ON up.usuario_producto_id = ue.usuario_producto_id JOIN producto p ON p.producto_id = up.producto_id "
                + "WHERE ue.usuario_id = :u AND p.codigo = 'TEMA_DULCE'", "u", cuenta) == 1, "Dulce, puesta");
        assertEquals(comidaCuenta + 2, cuantos(cuenta, "COMIDA_BASICA"),
                "la comida de regalo no pasa (la cuenta tuvo la suya); las compradas, sí");
        assertEquals(1, cuantos(cuenta, "OBJETO_ALFOMBRA_REDONDA"), "la alfombra no se duplica");
        assertEquals(saldoCuenta + 1290 - 1250 - 20 + 250, saldo(cuenta),
                "pasan las monedas del invitado salvo las 250 del logro de la identidad regalada");
        assertEquals(0, numero("SELECT count(*) FROM usuario_moneda m WHERE m.usuario_id = :u "
                + "AND m.origen = 'REGALO' AND m.referencia_id = :p", "u", cuenta,
                "p", producto("TEMA_NEOTOKYO_PLUS")), "ni el movimiento del regalo");
        assertEquals(0, numero("SELECT count(*) FROM usuario WHERE usuario_id = :u", "u", inv));
    }

    @Test
    void juntar_losRegalosQueLaCuentaNoTuvoPasan_peroLaIdentidadRegaladaNunca() throws Exception {
        String ip = "10.213.0.21";
        int cuenta = crearCuentaConIdentidad(ip, "sinregalo-juntar@example.com", null);
        JsonNode s = crearInvitado(ip);
        int inv = s.get("usuarioId").asInt();
        elegirIdentidad(ip, s, "TEMA_NEOTOKYO_PLUS");
        long saldoCuenta = saldo(cuenta);
        assertEquals(0, cuantos(cuenta, "COMIDA_BASICA"));

        // Lo que elegir identidad dejó en la sesión de Hibernate apunta al
        // invitado, que juntar borra: fuera antes.
        em.flush();
        em.clear();
        MvcResult r = juntar(ip, s, inv, "sinregalo-juntar@example.com", "secreta");
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());

        assertFalse(tieneProducto(cuenta, "TEMA_NEOTOKYO_PLUS"));
        assertFalse(tieneLogro(cuenta, "IDENTIDAD_NEOTOKYO_PLUS"));
        assertEquals(saldoCuenta, saldo(cuenta), "las 250 del logro no pasan");
        assertEquals(1, cuantos(cuenta, "COMIDA_BASICA"), "la comida de regalo pasa: la cuenta no tuvo la suya");
        assertTrue(tieneProducto(cuenta, "OBJETO_ALFOMBRA_REDONDA"), "la alfombra también");
    }

    @Test
    void juntar_conLaContrasenaMal_da400YNoMueveNada() throws Exception {
        crearCuenta("10.213.0.2", "mal-juntar@example.com");
        JsonNode s = crearInvitado("10.213.0.2");
        int inv = s.get("usuarioId").asInt();
        em.flush();
        sql("INSERT INTO usuario_moneda (usuario_id, cantidad, origen, fecha) VALUES (:u, 30, 'PRUEBA', now())",
                "u", inv);

        MvcResult r = juntar("10.213.0.2", s, inv, "mal-juntar@example.com", "otra");
        assertEquals(400, r.getResponse().getStatus());
        assertEquals(1, numero("SELECT count(*) FROM usuario WHERE usuario_id = :u", "u", inv));
        assertEquals(1, numero("SELECT count(*) FROM usuario_moneda WHERE usuario_id = :u AND cantidad = 30",
                "u", inv));
    }

    @Test
    void juntar_conUnCorreoQueNoExiste_da400() throws Exception {
        JsonNode s = crearInvitado("10.213.0.3");
        MvcResult r = juntar("10.213.0.3", s, s.get("usuarioId").asInt(), "nadie-juntar@example.com", "secreta");
        assertEquals(400, r.getResponse().getStatus());
    }

    @Test
    void juntar_desdeUnaCuentaQueNoEsInvitado_da409() throws Exception {
        crearCuenta("10.213.0.4", "dest-juntar@example.com");
        JsonNode s = crearInvitado("10.213.0.4");
        int otra = s.get("usuarioId").asInt();
        mockMvc.perform(post("/api/usuarios/" + otra + "/convertir")
                        .header("X-Forwarded-For", "10.213.0.4")
                        .header("Authorization", "Bearer " + s.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"orig-juntar@example.com\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        MvcResult login = mockMvc.perform(post("/api/usuarios/login")
                        .header("X-Forwarded-For", "10.213.0.4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"orig-juntar@example.com\",\"contrasena\":\"secreta\"}"))
                .andReturn();
        MvcResult r = juntar("10.213.0.4", cuerpo(login), otra, "dest-juntar@example.com", "secreta");
        assertEquals(409, r.getResponse().getStatus());
    }

    @Test
    void juntar_conLaSesionDeOtro_da403() throws Exception {
        crearCuenta("10.213.0.5", "x-juntar@example.com");
        JsonNode a = crearInvitado("10.213.0.5");
        JsonNode b = crearInvitado("10.213.0.5");
        MvcResult r = juntar("10.213.0.5", a, b.get("usuarioId").asInt(), "x-juntar@example.com", "secreta");
        assertEquals(403, r.getResponse().getStatus());
    }

    /**
     * Cada módulo que borra datos de un usuario al darse de baja también los
     * junta: si mañana sale un limpiador nuevo sin su fusionador, esto falla.
     * Los códigos de recuperación cuelgan del correo (el de relleno del
     * invitado): no hay nada que juntar.
     */
    private int categoria(int creador, String nombre, boolean archivada) {
        sql("INSERT INTO categoria (nombre, es_global, orden, creador_id, archivada) "
                + "VALUES (:n, false, 0, :u, :a)", "n", nombre, "u", creador, "a", archivada);
        return id("SELECT categoria_id FROM categoria WHERE creador_id = " + creador
                + " AND nombre = '" + nombre + "' ORDER BY categoria_id DESC");
    }

    private int habito(int propietario, String nombre, int categoria) {
        sql("INSERT INTO habito (nombre, frecuencia, meta, fecha_inicio, fecha_creacion, "
                + "recordatorio_activo, activo, propietario_id, tipo_id) "
                + "VALUES (:n, 'DIARIO', 1, current_date, now(), true, true, :u, :c)",
                "n", nombre, "u", propietario, "c", categoria);
        return id("SELECT habito_id FROM habito WHERE propietario_id = " + propietario
                + " AND nombre = '" + nombre + "'");
    }

    /** D-122: las categorías propias del invitado pasan a la cuenta; las del mismo nombre se funden. */
    @Test
    void juntar_lasCategoriasDelMismoNombreSeFundenYLasDemasPasan() throws Exception {
        int cuenta = crearCuenta("10.213.0.9", "luis-categorias@example.com");
        JsonNode s = crearInvitado("10.213.0.9");
        int inv = s.get("usuarioId").asInt();
        em.flush();

        int deLaCuenta = categoria(cuenta, "Lectura", false);
        int igual = categoria(inv, " lectura ", false);
        int otra = categoria(inv, "Yoga", false);
        int archivada = categoria(inv, "Vieja", true);
        int leer = habito(inv, "Leer", igual);
        int estirar = habito(inv, "Estirar", otra);

        MvcResult r = juntar("10.213.0.9", s, inv, "luis-categorias@example.com", "secreta");
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());

        assertEquals(deLaCuenta, numero("SELECT tipo_id FROM habito WHERE habito_id = :h", "h", leer),
                "el hábito pasa a la categoría de la cuenta con el mismo nombre");
        assertEquals(otra, numero("SELECT tipo_id FROM habito WHERE habito_id = :h", "h", estirar));
        assertEquals(4, numero("SELECT count(*) FROM categoria WHERE creador_id = :u", "u", cuenta),
                "las tres del invitado, también la archivada, pasan a la cuenta");
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = :c AND archivada",
                "c", igual), "la del mismo nombre queda archivada");
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = :c AND NOT archivada",
                "c", otra));
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = :c AND archivada",
                "c", archivada));
        assertEquals(1, numero("SELECT count(*) FROM categoria WHERE categoria_id = :c AND NOT archivada",
                "c", deLaCuenta));
    }

    /** D-122: la baja borra sus categorías aunque un hábito aún las lleve. */
    @Test
    void laBaja_borraSusCategoriasAunqueUnHabitoLasLleve() throws Exception {
        JsonNode s = crearInvitado("10.213.0.10");
        int inv = s.get("usuarioId").asInt();
        em.flush();
        int c = categoria(inv, "Correr", false);
        categoria(inv, "Vieja", true);
        habito(inv, "Correr 5 km", c);

        MvcResult r = mockMvc.perform(delete("/api/usuarios/" + inv)
                        .header("Authorization", "Bearer " + s.get("token").asText()))
                .andReturn();
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        assertEquals(0, numero("SELECT count(*) FROM categoria WHERE creador_id = :u", "u", inv));
        assertEquals(0, numero("SELECT count(*) FROM usuario WHERE usuario_id = :u", "u", inv));
    }

    @Test
    void cadaLimpiadorTieneSuFusionador() {
        Set<String> fusionados = fusionadores.stream()
                .map(f -> org.springframework.aop.support.AopUtils.getTargetClass(f).getSimpleName()
                        .replace("Fusionador", ""))
                .collect(Collectors.toSet());
        Set<String> limpiados = limpiadores.stream()
                .map(l -> org.springframework.aop.support.AopUtils.getTargetClass(l).getSimpleName()
                        .replace("Limpiador", ""))
                .filter(n -> !n.equals("Recuperacion"))
                .collect(Collectors.toSet());
        assertEquals(limpiados, fusionados);
    }
}
