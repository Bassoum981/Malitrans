package tech.bassoum.malitrans;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Ligne;
import tech.bassoum.malitrans.domain.utilisateur.model.Administrateur;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaginationIntegrationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Trajets admin : filtres date/ligne, pages et métadonnées")
    void trajetsPagines() throws Exception {
        Ligne ligne = creerLigne(300);
        for (int h = 6; h < 11; h++) {
            creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "%02d:00".formatted(h), "%02d:50".formatted(h));
        }
        creerTrajetStandard(); // autre ligne
        String url = "/api/admin/affectations?ligneId=" + ligne.getId() + "&date=" + JOUR;

        get(url + "&page=0&taille=2", creerAgentExploitation())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenu.length()").value(2))
                .andExpect(jsonPath("$.contenu[0].heureDebut").value("06:00:00"))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.page").value(0));
        get(url + "&page=2&taille=2", creerAgentExploitation())
                .andExpect(jsonPath("$.contenu.length()").value(1));
        get(url + "&taille=500", creerAgentExploitation()).andExpect(status().isBadRequest());
        get(url + "&page=-1", creerAgentExploitation()).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Passagers et abonnements : listes paginées réservées à l'admin")
    void listesAdmin() throws Exception {
        Administrateur admin = creerAdmin();
        for (int i = 0; i < 3; i++) {
            creerPassager();
        }
        get("/api/auth/passagers?taille=2", admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenu.length()").value(2))
                .andExpect(jsonPath("$.taille").value(2));
        get("/api/auth/passagers", creerPassager()).andExpect(status().isForbidden());

        activerOffreAbonnement(5000, 30);
        post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(creerPassager().getId()), creerCaissier()).andExpect(status().isCreated());
        get("/api/titres-transport?taille=10", admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
