package tech.bassoum.malitrans.billetterie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AbonnementIntegrationTest extends AbstractIntegrationTest {

    private Passager abonne;
    private Controleur receveur;

    @BeforeEach
    void offre() {
        activerOffreAbonnement(5000, 30);
        abonne = creerPassager();
        receveur = creerControleur();
    }

    private String souscrire() throws Exception {
        return lire(post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(abonne.getId()), creerCaissier())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.montantPaye").value(5000.0))
                .andExpect(jsonPath("$.modePaiement").value("ESPECES"))
                .andExpect(jsonPath("$.valideActuellement").value(true))
                .andReturn(), "$.codeTitre");
    }

    @Test
    @DisplayName("R9 : souscription en agence par le caissier, renouvellement prolongé à la fin du titre en cours")
    void souscriptionEtRenouvellement() throws Exception {
        souscrire();
        post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(abonne.getId()), creerCaissier())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateDebut").value(startsWith("2030-02-14")))
                .andExpect(jsonPath("$.dateFin").value(startsWith("2030-03-16")));
    }

    @Test
    @DisplayName("Scan abonnement : montée enregistrée, refusée si présentée deux fois sur le même trajet")
    void scanEtAntiPartage() throws Exception {
        String code = souscrire();
        Affectation trajet = creerTrajetStandard();
        String url = "/api/titres-transport/controler/" + code + "?affectationId=" + trajet.getId();

        post(url, null, receveur).andExpect(status().isOk());
        post(url, null, receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cet abonnement a déjà été présenté sur ce trajet."));

        get("/api/trajets?ligneId=" + trajet.getLigne().getId(), receveur)
                .andExpect(jsonPath("$[0].monteesControlees").value(1));
    }

    @Test
    @DisplayName("Scan abonnement : expiré → refus, et le statut EXPIRE est bien conservé")
    void abonnementExpire() throws Exception {
        String code = souscrire();
        Affectation trajetPlusTard = creerTrajet(creerLigne(300), creerVehicule(30, 20), creerChauffeur(), "10:00", "11:00");
        horloge.regler(JOUR.plusDays(31).atTime(10, 30));

        post("/api/titres-transport/controler/" + code + "?affectationId=" + trajetPlusTard.getId(), null, receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Titre de transport expiré")));

        get("/api/titres-transport/passager/" + abonne.getId(), abonne)
                .andExpect(jsonPath("$[0].statut").value("EXPIRE"));
    }
}
