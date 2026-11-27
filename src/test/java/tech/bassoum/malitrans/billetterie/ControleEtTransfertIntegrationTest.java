package tech.bassoum.malitrans.billetterie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.model.Ligne;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ControleEtTransfertIntegrationTest extends AbstractIntegrationTest {

    private Controleur receveurBus1;
    private Controleur receveurBus2;
    private Ligne ligne;
    private Affectation trajet1015;
    private Affectation trajet1030;
    private String numeroBillet;

    @BeforeEach
    void scenario() throws Exception {
        receveurBus1 = creerReceveurEnService();
        receveurBus2 = creerReceveurEnService();
        ligne = creerLigne(300);
        trajet1015 = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "10:15", "11:15");
        trajet1030 = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "10:30", "11:30");
        maintenant(10, 20);
        numeroBillet = lire(post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet1015.getId()), receveurBus1).andReturn(), "$.numeroBillet");
    }

    private String urlControle(Affectation trajet) {
        return "/api/billets/controler/" + numeroBillet + "?affectationId=" + trajet.getId();
    }

    private void interrompre(Affectation trajet, Controleur auteur) throws Exception {
        post("/api/trajets/" + trajet.getId() + "/interrompre", """
                {"description":"Crevaison"}""", auteur).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Scan sur son trajet : accepté et non consommant (scannable plusieurs fois)")
    void scanNonConsommant() throws Exception {
        for (int i = 0; i < 2; i++) {
            post(urlControle(trajet1015), null, receveurBus1)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.transfert").value(false))
                    .andExpect(jsonPath("$.billet.statut").value("VALIDE"));
        }
    }

    @Test
    @DisplayName("affectationId obligatoire, billet inconnu → 404")
    void parametresDuScan() throws Exception {
        post("/api/billets/controler/" + numeroBillet, null, receveurBus1).andExpect(status().isBadRequest());
        post("/api/billets/controler/INCONNU?affectationId=" + trajet1015.getId(), null, receveurBus1)
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Billet refusé sur un autre trajet tant que son trajet n'est pas interrompu")
    void refusSurAutreTrajet() throws Exception {
        maintenant(10, 35);
        post(urlControle(trajet1030), null, receveurBus2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Billet non valable sur ce trajet")));
    }

    @Test
    @DisplayName("R4 : après interruption, transfert accepté une seule fois sur le trajet suivant")
    void transfertApresPanne() throws Exception {
        interrompre(trajet1015, receveurBus1);
        maintenant(10, 35);

        post(urlControle(trajet1030), null, receveurBus2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transfert").value(true));

        post(urlControle(trajet1030), null, receveurBus2)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ce billet a déjà été utilisé pour un transfert."));

        get("/api/trajets?ligneId=" + ligne.getId(), receveurBus2)
                .andExpect(jsonPath("$[?(@.id == %d)].monteesControlees".formatted(trajet1030.getId())).value(1));
    }

    @Test
    @DisplayName("R4 : transfert refusé sur une autre ligne ou sur un trajet antérieur")
    void transfertLimite() throws Exception {
        Affectation autreLigne = creerTrajet(creerLigne(300), creerVehicule(30, 20), creerChauffeur(), "10:30", "11:30");
        Affectation trajetAnterieur = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "10:00", "11:00");
        interrompre(trajet1015, receveurBus1);
        maintenant(10, 35);

        post(urlControle(autreLigne), null, receveurBus2).andExpect(status().isBadRequest());
        post(urlControle(trajetAnterieur), null, receveurBus2).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("R4 : l'interruption passe le trajet INTERROMPU et le bus EN_PANNE")
    void effetsDeLInterruption() throws Exception {
        post("/api/trajets/" + trajet1015.getId() + "/interrompre", """
                {"description":"Moteur"}""", receveurBus1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("INTERROMPU"));

        Affectation recharge = affectationRepository.findById(trajet1015.getId()).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(recharge.getInterrompuLe()).isNotNull();
        org.assertj.core.api.Assertions.assertThat(recharge.getVehicule().getEtat())
                .isEqualTo(tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule.EN_PANNE);

        // Interrompre deux fois est refusé
        post("/api/trajets/" + trajet1015.getId() + "/interrompre", """
                {"description":"Moteur"}""", receveurBus1).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Un chauffeur ne peut interrompre que ses propres trajets")
    void chauffeurLimiteASesTrajets() throws Exception {
        post("/api/trajets/" + trajet1015.getId() + "/interrompre", """
                {"description":"Panne"}""", creerChauffeur()).andExpect(status().isForbidden());
        post("/api/trajets/" + trajet1015.getId() + "/interrompre", """
                {"description":"Panne"}""", trajet1015.getChauffeur()).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Un billet annulé est refusé au scan")
    void billetAnnuleRefuse() throws Exception {
        Integer id = lire(post(urlControle(trajet1015), null, receveurBus1).andReturn(), "$.billet.id");
        post("/api/billets/" + id + "/annuler", """
                {"motif":"Erreur"}""", creerCaissier()).andExpect(status().isOk());
        post(urlControle(trajet1015), null, receveurBus1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ce billet a été annulé et n'est plus valable."));
    }
}
