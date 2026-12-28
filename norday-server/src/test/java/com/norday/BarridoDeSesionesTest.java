package com.norday;

import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.SesionService;
import com.norday.core.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Todas las direcciones de la API, una a una (28-dic-2026): con la sesión de
 * una cuenta borrada, 401; con la de otra persona, nunca lo del dueño. La
 * lista sale de Spring, no de aquí: un endpoint nuevo entra solo.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BarridoDeSesionesTest {

    /** Las que se piden sin sesión (permitAll en SecurityConfig). */
    private static final Set<String> SIN_SESION = Set.of(
            "POST /api/usuarios/registro", "POST /api/usuarios/login", "POST /api/usuarios/login-google",
            "POST /api/usuarios/invitado", "POST /api/usuarios/invitado/entrar",
            "POST /api/usuarios/recuperar", "POST /api/usuarios/restablecer",
            "GET /api/version/{appId}");

    private static final AtomicInteger IP = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping rutas;
    @Autowired private UsuarioService usuarioService;
    @Autowired private SesionService sesionService;
    @Autowired private IUsuarioDAO usuarioDAO;
    @MockitoBean private JavaMailSender mailSender;

    private final List<Integer> creados = new ArrayList<>();
    private Usuario ana;

    private record Ruta(HttpMethod metodo, String patron) {
        @Override public String toString() { return metodo + " " + patron; }
    }

    @BeforeEach
    void crearAna() {
        ana = crear("ana");
    }

    @AfterEach
    void borrar() {
        for (int id : creados) {
            if (usuarioDAO.findById(id) != null) usuarioService.eliminarCuenta(id);
        }
    }

    private Usuario crear(String nombre) {
        String unico = nombre + "-" + UUID.randomUUID().toString().substring(0, 8);
        Usuario u = new Usuario("Prueba", unico, unico + "@barrido.test", "una-clave");
        usuarioService.registrar(u);
        creados.add(u.getUsuarioId());
        return u;
    }

    private List<Ruta> todas() {
        List<Ruta> lista = new ArrayList<>();
        rutas.getHandlerMethods().forEach((info, metodo) -> {
            for (String patron : info.getPatternValues()) {
                if (!patron.startsWith("/api/")) continue;
                assertFalse(info.getMethodsCondition().getMethods().isEmpty(), patron + " sin método");
                for (RequestMethod m : info.getMethodsCondition().getMethods()) {
                    lista.add(new Ruta(m.asHttpMethod(), patron));
                }
            }
        });
        return lista;
    }

    private int pedir(Ruta ruta, String url, String token) throws Exception {
        int n = IP.incrementAndGet();
        var peticion = request(ruta.metodo(), url)
                .header("X-Forwarded-For", "10.130." + n / 250 + "." + n % 250)
                .contentType(MediaType.APPLICATION_JSON).content("{}");
        if (token != null) peticion.header("Authorization", "Bearer " + token);
        return mockMvc.perform(peticion).andReturn().getResponse().getStatus();
    }

    /** El id de la cuenta donde la ruta lo pide; en lo demás, un 1. */
    private static String url(String patron, int usuarioId) {
        String url = patron.replace("{usuarioId}", "" + usuarioId);
        if (patron.startsWith("/api/usuarios/")) url = url.replace("{id}", "" + usuarioId);
        return url.replaceAll("\\{[^}]+}", "1");
    }

    private void todasDan401(String token) throws Exception {
        List<String> mal = new ArrayList<>();
        int miradas = 0;
        for (Ruta ruta : todas()) {
            if (SIN_SESION.contains(ruta.toString())) continue;
            miradas++;
            int estado = pedir(ruta, url(ruta.patron(), ana.getUsuarioId()), token);
            if (estado != 401) mal.add(estado + " " + ruta);
        }
        assertTrue(miradas > 60, "solo " + miradas);
        assertEquals(List.of(), mal.stream().sorted().toList());
    }

    @Test
    void conLaSesionDeUnaCuentaBorrada_todas401() throws Exception {
        String token = sesionService.tokenPara(ana);
        usuarioService.eliminarCuenta(ana.getUsuarioId());
        todasDan401(token);
    }

    @Test
    void conLaSesionDeUnInvitadoYaJuntado_todas401() throws Exception {
        Usuario invitado = usuarioService.crearInvitado("s".repeat(43));
        String token = sesionService.tokenPara(invitado);
        usuarioService.juntarInvitado(invitado.getUsuarioId(), ana.getEmail(), "una-clave");
        todasDan401(token);
    }

    @Test
    void sinSesion_todas401() throws Exception {
        todasDan401(null);
    }

    @Test
    void conUnaSesionCerrada_todas401() throws Exception {
        String token = sesionService.tokenPara(ana);
        sesionService.cerrarTodas(ana.getUsuarioId());
        todasDan401(token);
    }

    @Test
    void conLaSesionDeOtro_todasLasQueLlevanLaCuentaDan403() throws Exception {
        String deOtro = sesionService.tokenPara(crear("bea"));
        Set<String> mal = new TreeSet<>();
        int miradas = 0;
        for (Ruta ruta : todas()) {
            boolean llevaCuenta = ruta.patron().contains("{usuarioId}")
                    || (ruta.patron().startsWith("/api/usuarios/") && ruta.patron().contains("{id}"));
            if (!llevaCuenta) continue;
            miradas++;
            int estado = pedir(ruta, url(ruta.patron(), ana.getUsuarioId()), deOtro);
            if (estado != 403) mal.add(estado + " " + ruta);
        }
        assertTrue(miradas > 30, "solo " + miradas);
        assertEquals(Set.of(), mal);
        assertNotNull(usuarioDAO.findById(ana.getUsuarioId()), "la cuenta de Ana sigue ahí");
    }
}
