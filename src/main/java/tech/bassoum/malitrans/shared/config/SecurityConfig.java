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
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // --- Public : documentation, connexion, inscription passager ---
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**",
                                "/swagger-resources/**", "/webjars/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/connexion", "/api/auth/passagers/inscription").permitAll()

                        // --- Comptes passagers (accès à son propre compte vérifié dans PassagerApi) ---
                        .requestMatchers(HttpMethod.GET, "/api/auth/passagers").hasRole("ADMIN")
                        .requestMatchers("/api/auth/passagers/**").authenticated()

                        // --- Administration RH ---
                        .requestMatchers("/api/admin/employes/**").hasRole("ADMIN")

                        // --- Flotte ---
                        .requestMatchers(HttpMethod.GET, "/api/admin/vehicules/**")
                                .hasAnyRole("ADMIN", "RESPONSABLE_FLOTTE", "AGENT_EXPLOITATION")
                        .requestMatchers("/api/admin/vehicules/**").hasAnyRole("ADMIN", "RESPONSABLE_FLOTTE")

                        // --- Exploitation : lecture ouverte (apps usager / guichet), écriture réservée ---
                        .requestMatchers(HttpMethod.GET, "/api/admin/lignes/**", "/api/admin/affectations/**").authenticated()
                        .requestMatchers("/api/admin/lignes/**", "/api/admin/affectations/**")
                                .hasAnyRole("ADMIN", "AGENT_EXPLOITATION")

                        // --- Recherche de trajets (apps usager, guichet, contrôleur) ---
                        .requestMatchers(HttpMethod.GET, "/api/trajets/**").authenticated()

                        // --- Billetterie ---
                        .requestMatchers("/api/billets/controler/**", "/api/titres-transport/controler/**")
                                .hasAnyRole("CONTROLEUR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/billets/acheter")
                                .hasAnyRole("PASSAGER", "CAISSIER", "CONTROLEUR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/titres-transport/souscrire")
                                .hasAnyRole("PASSAGER", "CAISSIER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/titres-transport").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/configurations-abonnement/**").authenticated()
                        .requestMatchers("/api/configurations-abonnement/**").hasRole("ADMIN")

                        // --- Tout le reste exige un token valide ---
                        .anyRequest().authenticated()
                )
                // Ajout du filtre JWT avant le filtre d'authentification classique
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
