package tech.bassoum.malitrans.billetterie;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.enums.StatutTrajet;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VenteABordIntegrationTest extends AbstractIntegrationTest {

    private String achat(Affectation trajet) {
        return """
                {"affectationId":%d}""".formatted(trajet.getId());
    }

    @Test
    @DisplayName("R1/R6 : vente à bord en espèces pendant le trajet, billet VALIDE, vendeur tracé")
    void ventePendantLeTrajet() throws Exception {
        Controleur receveur = creerReceveurEnService();
        Affectation trajet = creerTrajetStandard();
        maintenant(10, 20);

        post("/api/billets/acheter", achat(trajet), receveur)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.numeroBillet").value(startsWith("MLT-")))
                .andExpect(jsonPath("$.montantPaye").value(300.0))
                .andExpect(jsonPath("$.modePaiement").value("ESPECES"))
                .andExpect(jsonPath("$.vendeurId").value(receveur.getId()))
                .andExpect(jsonPath("$.passagerNomComplet").value("Passager ponctuel"));
    }

    @Test
    @DisplayName("Vente rattachée au compte d'un passager s'il le présente")
    void venteRattacheeAuPassager() throws Exception {
        Passager passager = creerPassager();
        Affectation trajet = creerTrajetStandard();
        post("/api/billets/acheter", """
                {"affectationId":%d,"passagerId":%d}""".formatted(trajet.getId(), passager.getId()), creerReceveurEnService())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.passagerId").value(passager.getId()));
        get("/api/billets/passager/" + passager.getId(), passager)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("R2 : montée ouverte 15 min avant le départ, fermée avant et après le trajet")
    void fenetreDeMontee() throws Exception {
        Controleur receveur = creerReceveurEnService();
        Affectation trajet = creerTrajetStandard(); // 10:00 → 11:00

        maintenant(9, 40);
        post("/api/billets/acheter", achat(trajet), receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Ce trajet n'a pas encore commencé")));

        maintenant(9, 46);
        post("/api/billets/acheter", achat(trajet), receveur).andExpect(status().isCreated());

        maintenant(11, 1);
        post("/api/billets/acheter", achat(trajet), receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Ce trajet est terminé")));
    }

    @Test
    @DisplayName("R4 : plus de vente sur un trajet interrompu")
    void pasDeVenteSurTrajetInterrompu() throws Exception {
        Affectation trajet = creerTrajetStandard();
        trajet.setStatut(StatutTrajet.INTERROMPU);
        affectationRepository.save(trajet);

        post("/api/billets/acheter", achat(trajet), creerReceveurEnService())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ce trajet a été interrompu : montée impossible."));
    }

    @Test
    @DisplayName("R5 : la capacité ne bloque jamais la vente, la surcharge est signalée")
    void capaciteIndicative() throws Exception {
        Controleur receveur = creerReceveurEnService();
        Affectation trajet = creerTrajet(creerLigne(250), creerVehicule(1, 1), creerChauffeur(), "10:00", "11:00");

        for (int i = 0; i < 3; i++) {
            post("/api/billets/acheter", achat(trajet), receveur).andExpect(status().isCreated());
        }

        get("/api/trajets?ligneId=" + trajet.getLigne().getId(), receveur)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].capaciteTotale").value(2))
                .andExpect(jsonPath("$[0].billetsVendus").value(3))
                .andExpect(jsonPath("$[0].placesRestantes").value(0))
                .andExpect(jsonPath("$[0].surcharge").value(true));
    }

    @Test
    @DisplayName("R7 : annulation par contre-écriture, réservée au caissier/admin, motif obligatoire")
    void annulation() throws Exception {
        Controleur receveur = creerReceveurEnService();
        Affectation trajet = creerTrajetStandard();
        Integer billetId = lire(post("/api/billets/acheter", achat(trajet), receveur).andReturn(), "$.id");

        post("/api/billets/" + billetId + "/annuler", """
                {"motif":"Erreur"}""", receveur).andExpect(status().isForbidden());
        post("/api/billets/" + billetId + "/annuler", """
                {"motif":" "}""", creerCaissier()).andExpect(status().isBadRequest());

        post("/api/billets/" + billetId + "/annuler", """
                {"motif":"Double vente par erreur"}""", creerCaissier())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULE"))
                .andExpect(jsonPath("$.motifAnnulation").value("Double vente par erreur"))
                .andExpect(jsonPath("$.dateAnnulation").isNotEmpty());

        post("/api/billets/" + billetId + "/annuler", """
                {"motif":"Encore"}""", creerCaissier())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ce billet est déjà annulé."));
    }
}
