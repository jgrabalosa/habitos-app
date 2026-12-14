package com.norday.core.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private JwtFilter jwtFilter;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/usuarios/registro",
                                "/api/usuarios/login",
                                "/api/usuarios/login-google",
                                // Cuenta de invitado: rutas de API, no de la web estática.
                                "/api/usuarios/invitado",
                                "/api/usuarios/invitado/entrar",
                                "/",
                                // Estáticos: sólo la landing y las dos páginas
                                // legales que exige Google Play. El dashboard
                                // web antiguo se borró el 12-sep-2026. /js/
                                // guarda únicamente el script de la landing.
                                // No se añade nada más aquí: si algún día hay
                                // app web, se empieza de cero.
                                "/index.html",
                                "/js/**",
                                "/img/**",
                                "/favicon.ico",
                                "/eliminar-cuenta.html",
                                "/privacidad.html",
                                "/api/usuarios/recuperar",
                                "/api/usuarios/restablecer",
                                // Versión mínima de cada app: se pide antes del login.
                                "/api/version/*",
                                // Los errores que Spring reenvía por dentro a
                                // /error no llevan la sesión: sin esto, un fallo
                                // con sesión válida saldría como 401 y la app
                                // cerraría la sesión sin motivo.
                                "/error"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                // Sin sesión válida (sin token, caducado o mal firmado) se
                // responde 401. Por defecto Spring daba 403, lo mismo que al
                // pedir datos de otro usuario, y la app no podía distinguir
                // «tu sesión ha caducado» de «esto no es tuyo».
                .exceptionHandling(e -> e.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(
                "http://localhost:8080",
                "https://api.norday.app"
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}