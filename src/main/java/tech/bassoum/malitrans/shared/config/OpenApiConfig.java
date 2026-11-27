package tech.bassoum.malitrans.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI (Swagger UI : /swagger-ui.html). Le schéma « bearer » permet de tester
 * les routes protégées : bouton « Authorize », coller le token renvoyé par POST /api/auth/connexion.
 */
@Configuration
public class OpenApiConfig {

    private static final String SCHEMA_JWT = "jwt";

    @Bean
    public OpenAPI malitransOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("MaliTrans API")
                        .version("MVP")
                        .description("Billetterie à bord en espèces, abonnements, exploitation et terminaux hors ligne. "
                                + "Guide d'intégration : docs/API.md"))
                .components(new Components().addSecuritySchemes(SCHEMA_JWT, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEMA_JWT));
    }
}
