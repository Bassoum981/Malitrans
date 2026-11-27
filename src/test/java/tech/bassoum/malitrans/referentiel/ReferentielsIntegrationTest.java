package tech.bassoum.malitrans.referentiel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Ligne;
import tech.bassoum.malitrans.domain.utilisateur.model.Administrateur;
import tech.bassoum.malitrans.domain.utilisateur.model.AgentExploitation;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Référentiels d'administration : offres d'abonnement, lignes, véhicules, comptes passagers, services receveur. */
class ReferentielsIntegrationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Offres d'abonnement : création, liste, offre active, modification, validation, droits")
    void configurationsAbonnement() throws Exception {
        Administrateur admin = creerAdmin();
        get("/api/configurations-abonnement/active", creerPassager()).andExpect(status().isNotFound());

        Integer id = lire(post("/api/configurations-abonnement", """
                {"libelle":"Pass mensuel","prix":5000,"dureeJours":30,"actif":true}""", admin)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.libelle").value("Pass mensuel"))
                .andReturn(), "$.id");

        get("/api/configurations-abonnement", admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(hasItem(id)));
        get("/api/configurations-abonnement/active", creerPassager())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prix").value(5000.0));

        put("/api/configurations-abonnement/" + id, """
                {"libelle":"Pass mensuel","prix":5500,"dureeJours":30,"actif":true}""", admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prix").value(5500.0));
        put("/api/configurations-abonnement/999999", """
                {"libelle":"X","prix":1,"dureeJours":1,"actif":true}""", admin).andExpect(status().isNotFound());

        post("/api/configurations-abonnement", """
                {"libelle":"","prix":-1,"dureeJours":0}""", admin)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.prix").exists());
        post("/api/configurations-abonnement", """
                {"libelle":"Pirate","prix":1,"dureeJours":1,"actif":true}""", creerCaissier()).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Lignes : liste admin et apps, création, modification")
    void lignes() throws Exception {
        AgentExploitation agent = creerAgentExploitation();
        Integer id = lire(post("/api/admin/lignes", """
                {"numero":"L-99","nom":"Kalaban - Centre","couleur":"#1F6FEB","distance":12.5,"tarif":250}""", agent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value("L-99"))
                .andReturn(), "$.id");
        post("/api/admin/lignes", """
                {"nom":"Sans numéro"}""", agent).andExpect(status().isBadRequest());

        get("/api/admin/lignes", agent).andExpect(status().isOk()).andExpect(jsonPath("$[*].id").value(hasItem(id)));
        get("/api/lignes", creerPassager()).andExpect(status().isOk()).andExpect(jsonPath("$[*].numero").value(hasItem("L-99")));

        put("/api/admin/lignes/" + id, """
                {"numero":"L-99","nom":"Kalaban - Grand Marché","distance":13,"tarif":300}""", agent)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tarif").value(300.0));
        put("/api/admin/lignes/999999", """
                {"numero":"L-X","nom":"X"}""", agent).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Véhicules : création, liste, lecture, suppression")
    void vehicules() throws Exception {
        Administrateur admin = creerAdmin();
        Integer id = lire(post("/api/admin/vehicules", """
                {"numeroBus":"B-12","immatriculation":"BKO-1212-ML","marque":"Tata","modele":"LP 909","annee":2024,
                 "capaciteAssise":32,"capaciteDebout":28,"etat":"EN_SERVICE","gpsActif":true}""", admin)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.immatriculation").value("BKO-1212-ML"))
                .andReturn(), "$.id");

        get("/api/admin/vehicules", creerResponsableFlotte())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(hasItem(id)));
        get("/api/admin/vehicules/" + id, admin).andExpect(status().isOk()).andExpect(jsonPath("$.capaciteAssise").value(32));
        get("/api/admin/vehicules/999999", admin).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Véhicule introuvable avec l'ID : 999999"));

        delete("/api/admin/vehicules/" + id, admin).andExpect(status().isNoContent());
        delete("/api/admin/vehicules/" + id, admin).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Compte passager : modification et suppression de son propre compte uniquement")
    void comptePassager() throws Exception {
        Passager passager = creerPassager();
        Passager autre = creerPassager();
        String json = """
                {"email":"%s","motDePasse":"Nouveau123!","nom":"Keita","prenom":"Moussa","telephone":"+22370111111","adresse":"Hamdallaye"}
                """.formatted(passager.getEmail());

        put("/api/auth/passagers/" + passager.getId(), json, passager)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Keita"))
                .andExpect(jsonPath("$.adresse").value("Hamdallaye"));
        put("/api/auth/passagers/" + passager.getId(), """
                {"email":"%s","motDePasse":"Nouveau123!","nom":"X","prenom":"Y","telephone":"1"}""".formatted(autre.getEmail()), passager)
                .andExpect(status().isBadRequest());
        put("/api/auth/passagers/" + autre.getId(), json, passager).andExpect(status().isForbidden());

        delete("/api/auth/passagers/" + passager.getId(), passager).andExpect(status().isNoContent());
        delete("/api/auth/passagers/" + autre.getId(), creerAdmin()).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Services receveur : liste par statut pour la supervision")
    void servicesReceveur() throws Exception {
        creerReceveurEnService();
        get("/api/services-receveur?statut=OUVERT", creerCaissier())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].statut").value("OUVERT"));
        get("/api/services-receveur", creerCaissier()).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        get("/api/services-receveur?statut=INCONNU", creerCaissier()).andExpect(status().isBadRequest());
    }
}
