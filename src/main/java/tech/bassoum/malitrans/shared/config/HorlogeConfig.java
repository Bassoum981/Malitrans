package tech.bassoum.malitrans.shared.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Horloge applicative injectable : toutes les règles dépendant de l'heure (fenêtre de montée,
 * validité des abonnements, trajets à venir) l'utilisent, ce qui les rend testables.
 */
@Configuration
public class HorlogeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
