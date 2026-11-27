package tech.bassoum.malitrans.securite;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.utilisateur.model.Administrateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SuspensionIntegrationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("Compte suspendu : connexion refusée et token existant immédiatement inopérant ; réactivation")
    void compteSuspendu() throws Exception {
        Administrateur admin = creerAdmin();
        Controleur receveur = creerReceveurEnService();
        Affectation trajet = creerTrajetStandard();
        String token = "Bearer " + jwtService.generateToken(receveur);

        post("/api/admin/utilisateurs/" + receveur.getId() + "/suspendre", null, admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("SUSPENDU"));

        post("/api/auth/connexion", """
                {"email":"%s","motDePasse":"Secret123!"}""".formatted(receveur.getEmail()), null)
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/billets/acheter")
                        .header("Authorization", token)
                        .contentType("application/json")
                        .content("{\"affectationId\":%d}".formatted(trajet.getId())))
                .andExpect(status().isForbidden());

        post("/api/admin/utilisateurs/" + receveur.getId() + "/reactiver", null, admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACTIF"));
        post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), receveur).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Suspension : réservée à l'admin, impossible sur son propre compte")
    void reglesDeSuspension() throws Exception {
        Administrateur admin = creerAdmin();
        Passager passager = creerPassager();
        post("/api/admin/utilisateurs/" + passager.getId() + "/suspendre", null, creerCaissier())
                .andExpect(status().isForbidden());
        post("/api/admin/utilisateurs/" + admin.getId() + "/suspendre", null, admin)
                .andExpect(status().isBadRequest());
        post("/api/admin/utilisateurs/999999/suspendre", null, admin).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Abonnement suspendu : refusé au scan, absent du QR, listé dans les données embarquées ; réactivation")
    void abonnementSuspendu() throws Exception {
        activerOffreAbonnement(5000, 30);
        Passager abonne = creerPassager();
        String code = lire(post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(abonne.getId()), creerCaissier()).andReturn(), "$.codeTitre");
        Affectation trajet = creerTrajetStandard();
        Controleur receveur = creerControleur();

        post("/api/titres-transport/" + code + "/suspendre", null, abonne).andExpect(status().isForbidden());
        post("/api/titres-transport/" + code + "/suspendre", null, creerCaissier())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("SUSPENDU"));

        post("/api/titres-transport/controler/" + code + "?affectationId=" + trajet.getId(), null, receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Titre de transport suspendu."));
        get("/api/titres-transport/" + code + "/qr", abonne).andExpect(status().isBadRequest());

        PosTest.enrolerEtVerifierSuspendus(this, code);

        post("/api/titres-transport/" + code + "/reactiver", null, creerCaissier())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ACTIF"));
        post("/api/titres-transport/controler/" + code + "?affectationId=" + trajet.getId(), null, receveur)
                .andExpect(status().isOk());
    }

    /** Petit utilitaire pour vérifier la liste des abonnements suspendus embarquée sur un POS. */
    static final class PosTest {
        static void enrolerEtVerifierSuspendus(SuspensionIntegrationTest t, String code) throws Exception {
            tech.bassoum.malitrans.support.PosSimule pos = new tech.bassoum.malitrans.support.PosSimule("S" + System.nanoTime() % 100000);
            t.post("/api/admin/appareils", """
                    {"code":"%s","clePublique":"%s"}""".formatted(pos.code(), pos.clePublique()), t.creerAdmin())
                    .andExpect(status().isCreated());
            t.get("/api/sync/donnees-embarquees?appareilCode=" + pos.code(), t.creerControleur())
                    .andExpect(jsonPath("$.abonnementsSuspendus").value(hasItem(code)));
        }
    }
}
