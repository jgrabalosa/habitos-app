package com.norday;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Los trabajos con hora (avisos, limpieza de invitados). Aparte de
 * {@link NordayApplication} para que {@link ImportarContenido}, que arranca otro
 * proceso contra la misma base, no los lance por segunda vez.
 */
@Configuration
@Profile("!" + ImportarContenido.PERFIL)
@EnableScheduling
class Programados {
}
