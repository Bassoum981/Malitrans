package tech.bassoum.malitrans.shared.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tech.bassoum.malitrans.shared.security.JwtAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                // Console H2 (profil h2) : affichée dans des iframes de même origine
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // --- Public : documentation, connexion, inscription passager ---
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**",
                                "/swagger-resources/**", "/webjars/**").permitAll()
                        // --- Console H2 (dev local uniquement, active seulement avec le profil h2) ---
                        .requestMatchers("/h2-console/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/connexion", "/api/auth/passagers/inscription").permitAll()

                        // --- Comptes passagers (accès à son propre compte vérifié dans PassagerApi) ---
                        .requestMatchers(HttpMethod.GET, "/api/auth/passagers").hasRole("ADMIN")
                        .requestMatchers("/api/auth/passagers/**").authenticated()

                        // --- Terminaux POS (R10) ---
                        .requestMatchers("/api/admin/appareils/**").hasRole("ADMIN")
                        .requestMatchers("/api/sync/**").hasRole("CONTROLEUR")

                        // --- Suspension des comptes et des abonnements ---
                        .requestMatchers("/api/admin/utilisateurs/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/titres-transport/*/suspendre", "/api/titres-transport/*/reactiver")
                                .hasAnyRole("CAISSIER", "ADMIN")

                        // --- Administration RH ---
                        .requestMatchers("/api/admin/employes/**").hasRole("ADMIN")

                        // --- Flotte ---
                        .requestMatchers(HttpMethod.GET, "/api/admin/vehicules/**")
                                .hasAnyRole("ADMIN", "RESPONSABLE_FLOTTE", "AGENT_EXPLOITATION")
                        .requestMatchers("/api/admin/vehicules/**").hasAnyRole("ADMIN", "RESPONSABLE_FLOTTE")

                        // --- Exploitation : lecture ouverte (apps usager / guichet), écriture réservée ---
                        .requestMatchers(HttpMethod.GET, "/api/admin/affectations/a-reaffecter")
                                .hasAnyRole("ADMIN", "AGENT_EXPLOITATION", "RESPONSABLE_FLOTTE")
                        .requestMatchers(HttpMethod.GET, "/api/admin/lignes/**", "/api/admin/affectations/**").authenticated()
                        .requestMatchers("/api/admin/lignes/**", "/api/admin/affectations/**")
                                .hasAnyRole("ADMIN", "AGENT_EXPLOITATION")

                        // --- Trajets : recherche (apps) et interruption pour panne (R4) ---
                        .requestMatchers(HttpMethod.GET, "/api/trajets/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/trajets/*/interrompre")
                                .hasAnyRole("CONTROLEUR", "CHAUFFEUR", "AGENT_EXPLOITATION", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/trajets/*/demarrer", "/api/trajets/*/terminer")
                                .hasAnyRole("CHAUFFEUR", "AGENT_EXPLOITATION", "ADMIN")
                        .requestMatchers("/api/chauffeur/**").hasRole("CHAUFFEUR")

                        // --- Réseau : consultation (apps) et arrêts (exploitation) ---
                        .requestMatchers(HttpMethod.GET, "/api/lignes/**").authenticated()
                        .requestMatchers("/api/admin/arrets/**").hasAnyRole("ADMIN", "AGENT_EXPLOITATION")

                        // --- Billetterie ---
                        .requestMatchers("/api/billets/controler/**", "/api/titres-transport/controler/**")
                                .hasAnyRole("CONTROLEUR", "ADMIN")
                        // R1 : billet vendu à bord par le receveur uniquement
                        .requestMatchers(HttpMethod.POST, "/api/billets/acheter").hasRole("CONTROLEUR")
                        // R7 : annulation (contre-écriture) réservée à la supervision
                        .requestMatchers(HttpMethod.POST, "/api/billets/*/annuler").hasAnyRole("CAISSIER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/billets/trajet/**").hasAnyRole("CAISSIER", "AGENT_EXPLOITATION", "ADMIN")
                        // R9 : abonnement vendu en agence par le caissier
                        .requestMatchers(HttpMethod.POST, "/api/titres-transport/souscrire").hasAnyRole("CAISSIER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/titres-transport").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/titres-transport/*/qr").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/configurations-abonnement/**").authenticated()
                        .requestMatchers("/api/configurations-abonnement/**").hasRole("ADMIN")

                        // --- Cash traçable (R8) : services des receveurs et versements ---
                        .requestMatchers(HttpMethod.POST, "/api/services-receveur/ouvrir").hasRole("CONTROLEUR")
                        .requestMatchers(HttpMethod.GET, "/api/services-receveur/en-cours").hasRole("CONTROLEUR")
                        .requestMatchers(HttpMethod.POST, "/api/services-receveur/*/cloturer")
                                .hasAnyRole("CONTROLEUR", "CAISSIER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/services-receveur/*/versement").hasAnyRole("CAISSIER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/services-receveur/*")
                                .hasAnyRole("CONTROLEUR", "CAISSIER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/services-receveur").hasAnyRole("CAISSIER", "ADMIN")

                        // --- Rapports ---
                        .requestMatchers(HttpMethod.GET, "/api/rapports/recettes").hasAnyRole("CAISSIER", "ADMIN")
                        .requestMatchers("/api/rapports/**").hasRole("ADMIN")

                        // --- Tout le reste exige un token valide ---
                        .anyRequest().authenticated()
                )
                // Ajout du filtre JWT avant le filtre d'authentification classique
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
