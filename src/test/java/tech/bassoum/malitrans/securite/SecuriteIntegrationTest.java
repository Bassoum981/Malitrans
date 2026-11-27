package tech.bassoum.malitrans.securite;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecuriteIntegrationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Inscription passager publique, rôle forcé à ROLE_PASSAGER")
    void inscriptionPublique() throws Exception {
        String json = """
                {"email":"nouveau@test.ml","motDePasse":"Secret123!","nom":"Traoré","prenom":"Awa","telephone":"+22370000001"}
                """;
        post("/api/auth/passagers/inscription", json, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("nouveau@test.ml"))
                .andExpect(jsonPath("$.role").value("ROLE_PASSAGER"));
    }

    @Test
    @DisplayName("Connexion : mauvais mot de passe → 401, bon mot de passe → token")
    void connexion() throws Exception {
        Passager p = creerPassager();
        post("/api/auth/connexion", """
                {"email":"%s","motDePasse":"mauvais"}""".formatted(p.getEmail()), null)
                .andExpect(status().isUnauthorized());
        post("/api/auth/connexion", """
                {"email":"%s","motDePasse":"Secret123!"}""".formatted(p.getEmail()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.type").value("Bearer"))
                .andExpect(jsonPath("$.role").value("ROLE_PASSAGER"));
    }

    @Test
    @DisplayName("Les routes de compte passager ne sont plus accessibles sans token")
    void comptePassagerSansToken() throws Exception {
        Passager p = creerPassager();
        get("/api/auth/passagers/" + p.getId(), null).andExpect(status().isForbidden());
        delete("/api/auth/passagers/" + p.getId(), null).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Un passager n'accède ni au compte ni aux billets d'un autre passager")
    void appartenanceDesDonnees() throws Exception {
        Passager alice = creerPassager();
        Passager bob = creerPassager();
        get("/api/auth/passagers/" + alice.getId(), alice).andExpect(status().isOk());
        get("/api/auth/passagers/" + bob.getId(), alice).andExpect(status().isForbidden());
        get("/api/billets/passager/" + bob.getId(), alice).andExpect(status().isForbidden());
        get("/api/titres-transport/passager/" + bob.getId(), alice).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("R1/R9 : un passager ne peut ni acheter un billet ni souscrire un abonnement")
    void passagerNAchetePas() throws Exception {
        Passager p = creerPassager();
        Affectation trajet = creerTrajetStandard();
        post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), p)
                .andExpect(status().isForbidden());
        post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(p.getId()), p)
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Seul un admin gère les employés ; le caissier ne vend pas de billet à bord")
    void matriceDesRoles() throws Exception {
        get("/api/admin/employes/chauffeurs", creerCaissier()).andExpect(status().isForbidden());
        Affectation trajet = creerTrajetStandard();
        post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), creerCaissier())
                .andExpect(status().isForbidden());
    }
}
