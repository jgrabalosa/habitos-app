package com.norday.core.service;

import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import jakarta.mail.MessagingException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Monta y envía el correo de bienvenida: la plantilla HTML
 * ({@code correo/bienvenida.html}) con sus marcadores {@code {{...}}}
 * resueltos con las claves {@code email.bienvenida.*} del bundle, en el idioma
 * del usuario.
 *
 * <b>Cada app, su correo</b> (T-230): Norday Habits usa
 * {@code email.bienvenida.*} (su bundle); cualquier otra app, las suyas con su
 * appId delante ({@code enfoque.email.bienvenida.*}, en el bundle de enfoque).
 * Una app sin correo propio (ninguna clave {@code <app>.email.bienvenida.asunto})
 * manda el de Habits, como antes de T-230.
 *
 * Motor: no contiene ni una frase. Textos, enlaces e imágenes viven en el
 * bundle y en los recursos del classpath.
 *
 * Sin motor de plantillas: sustitución de marcadores. Todo valor que entra en
 * el HTML se escapa, y el nombre el primero, porque lo escribe el usuario.
 */
@Service
public class CorreoBienvenidaService {

    static final String PLANTILLA = "correo/bienvenida.html";

    /** Identificador de {@code cid:} → recurso del classpath. */
    static final Map<String, String> IMAGENES = Map.of(
            "nori", "correo/img/nori.png",
            "instagram", "correo/img/instagram.png",
            "tiktok", "correo/img/tiktok.png");

    private static final Pattern MARCADOR = Pattern.compile("\\{\\{(\\w+)}}");

    private final EmailService emailService;
    private final TextosService textosService;

    public CorreoBienvenidaService(EmailService emailService, TextosService textosService) {
        this.emailService = emailService;
        this.textosService = textosService;
    }

    /** El de Norday Habits: quien no dice desde qué app se registra. */
    public void enviar(Usuario usuario) throws MessagingException, UnsupportedEncodingException {
        enviar(usuario, AppNorday.HABITOS);
    }

    /** El de la app desde la que se ha creado la cuenta ({@link AppNorday}). */
    public void enviar(Usuario usuario, String app) throws MessagingException, UnsupportedEncodingException {
        Locale locale = textosService.localeDe(usuario);
        String prefijo = prefijo(app, locale);
        Map<String, Resource> imagenes = new LinkedHashMap<>();
        IMAGENES.forEach((cid, ruta) -> imagenes.put(cid, new ClassPathResource(ruta)));
        emailService.enviarHtml(
                usuario.getEmail(),
                textosService.texto(prefijo + "asunto", locale),
                html(usuario, app),
                texto(usuario, app),
                textosService.texto(prefijo + "remitente", locale),
                imagenes);
    }

    /**
     * Las claves de esa app: {@code email.bienvenida.} para Habits (y para
     * quien no dice app), {@code <app>.email.bienvenida.} si la app tiene las
     * suyas, y las de Habits si no.
     */
    String prefijo(String app, Locale locale) {
        if (app == null || AppNorday.HABITOS.equals(app)) {
            return PREFIJO_HABITOS;
        }
        String propio = app + "." + PREFIJO_HABITOS;
        return textosService.existe(propio + "asunto", locale) ? propio : PREFIJO_HABITOS;
    }

    private static final String PREFIJO_HABITOS = "email.bienvenida.";

    public String html(Usuario usuario) {
        return html(usuario, AppNorday.HABITOS);
    }

    public String html(Usuario usuario, String app) {
        Locale locale = textosService.localeDe(usuario);
        String p = prefijo(app, locale);
        Map<String, String> valores = new LinkedHashMap<>();
        valores.put("idioma", etiquetaIdioma(locale));
        valores.put("marca", t(p, "marca", locale));
        valores.put("asunto", t(p, "asunto", locale));
        valores.put("vistaPrevia", t(p, "vistaPrevia", locale));
        valores.put("altNori", t(p, "altNori", locale));
        valores.put("titular", titular(usuario, p, locale));
        valores.put("parrafo1", t(p, "parrafo1", locale));
        valores.put("parrafo2", t(p, "parrafo2", locale));
        valores.put("parrafo3", t(p, "parrafo3", locale));
        valores.put("boton", t(p, "boton", locale));
        valores.put("firma", t(p, "firma", locale));
        valores.put("redes", t(p, "redes", locale));
        valores.put("pie", t(p, "pie", locale));
        valores.put("enlacePlay", t(p, "enlace.play", locale));
        valores.put("enlaceInstagram", t(p, "enlace.instagram", locale));
        valores.put("enlaceTikTok", t(p, "enlace.tiktok", locale));

        String plantilla = leerPlantilla();
        StringBuilder salida = new StringBuilder(plantilla.length() + 1024);
        Matcher m = MARCADOR.matcher(plantilla);
        while (m.find()) {
            String valor = valores.get(m.group(1));
            if (valor == null) {
                throw new IllegalStateException("Marcador sin valor en " + PLANTILLA + ": " + m.group(1));
            }
            m.appendReplacement(salida, Matcher.quoteReplacement(escapar(valor)));
        }
        m.appendTail(salida);
        return salida.toString();
    }

    public String texto(Usuario usuario) {
        return texto(usuario, AppNorday.HABITOS);
    }

    public String texto(Usuario usuario, String app) {
        Locale locale = textosService.localeDe(usuario);
        String p = prefijo(app, locale);
        return String.join("\n\n",
                titular(usuario, p, locale),
                t(p, "parrafo1", locale),
                t(p, "parrafo2", locale),
                t(p, "parrafo3", locale),
                t(p, "boton", locale) + ": " + t(p, "enlace.play", locale),
                t(p, "firma", locale),
                t(p, "redes", locale) + "\nInstagram: " + t(p, "enlace.instagram", locale)
                        + "\nTikTok: " + t(p, "enlace.tiktok", locale),
                t(p, "pie", locale)) + "\n";
    }

    private String t(String prefijo, String clave, Locale locale) {
        // Sin argumentos: Spring no pasa el texto por MessageFormat y el
        // apóstrofo simple sale tal cual.
        return textosService.texto(prefijo + clave, locale);
    }

    private String titular(Usuario usuario, String prefijo, Locale locale) {
        String nombre = primerNombre(usuario.getNombre());
        if (nombre.isEmpty()) {
            return t(prefijo, "titularSinNombre", locale);
        }
        // Con argumento sí pasa por MessageFormat: ahí el apóstrofo va doblado.
        return textosService.texto(prefijo + "titular", locale, nombre);
    }

    /** Primera palabra del nombre, sin espacios alrededor; vacía si no hay. */
    static String primerNombre(String nombre) {
        if (nombre == null) {
            return "";
        }
        String limpio = nombre.strip();
        int espacio = limpio.indexOf(' ');
        return espacio < 0 ? limpio : limpio.substring(0, espacio);
    }

    /** es, en o pt-PT: el portugués del producto es el europeo. */
    private static String etiquetaIdioma(Locale locale) {
        return switch (locale.getLanguage()) {
            case "en" -> "en";
            case "pt" -> "pt-PT";
            default -> "es";
        };
    }

    static String escapar(String valor) {
        StringBuilder sb = new StringBuilder(valor.length() + 16);
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String leerPlantilla() {
        try {
            return new String(new ClassPathResource(PLANTILLA).getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer " + PLANTILLA, e);
        }
    }
}
