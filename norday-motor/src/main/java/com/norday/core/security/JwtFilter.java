package com.norday.core.security;

import com.norday.core.model.AppNorday;
import com.norday.core.service.SesionService;
import com.norday.core.service.UltimoAccesoService;
import com.norday.core.service.UsoAppService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.ArrayList;

@Component
public class JwtFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private SesionService sesionService;

    @Autowired
    private UltimoAccesoService ultimoAccesoService;

    @Autowired
    private UsoAppService usoAppService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);

            if (jwtUtil.isTokenValid(token)) {
                // Sin el claim del id no se autentica: son tokens de antes de
                // que el id viajara en el JWT. Quedan invalidados a propósito.
                Integer usuarioId = jwtUtil.extractUsuarioId(token);

                // Y de una tanda ya cerrada (contraseña nueva), tampoco: 401.
                if (usuarioId != null
                        && sesionService.sigueValiendo(usuarioId, jwtUtil.extractVersionSesion(token))) {
                    UsuarioAutenticado principal = new UsuarioAutenticado(
                            usuarioId, jwtUtil.extractEmail(token));

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    principal, null, new ArrayList<>());

                    authentication.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(request));

                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    // Mide quién abre la app (una vez al día por usuario). Nunca
                    // rompe la petición: el servicio captura cualquier fallo.
                    ultimoAccesoService.anotar(usuarioId);

                    // Qué app del ecosistema es (cabecera X-Norday-App; sin ella,
                    // la APK ya instalada). Una desconocida da null y no anota.
                    usoAppService.anotar(usuarioId,
                            AppNorday.deCabecera(request.getHeader("X-Norday-App")));
                }
            }
        }

        filterChain.doFilter(request, response);
    }
}