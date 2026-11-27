package tech.bassoum.malitrans.paiement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Caissier;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CashTracableIntegrationTest extends AbstractIntegrationTest {

    @Autowired PaiementRepository paiementRepository;
    @Autowired jakarta.persistence.EntityManager entityManager;

    private Controleur receveur;
    private Caissier caissier;
    private Affectation trajet; // 10:00 → 11:00, tarif 300 FCFA

    @BeforeEach
    void scenario() {
        receveur = creerControleur();
        caissier = creerCaissier();
        trajet = creerTrajetStandard();
        maintenant(10, 15);
    }

    private Integer ouvrirService() throws Exception {
        return lire(post("/api/services-receveur/ouvrir", null, receveur)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("OUVERT"))
                .andReturn(), "$.id");
    }

    private Integer vendre() throws Exception {
        return lire(post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), receveur)
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    private void cloturer(Integer serviceId) throws Exception {
        post("/api/services-receveur/" + serviceId + "/cloturer", null, receveur)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CLOTURE"));
    }

    private String versement(double montant, String commentaire) {
        return commentaire == null
                ? """
                  {"montantRemis":%s}""".formatted(montant)
                : """
                  {"montantRemis":%s,"commentaire":"%s"}""".formatted(montant, commentaire);
    }

    @Test
    @DisplayName("R8 : pas de vente sans service ouvert, ni après sa clôture")
    void venteExigeUnServiceOuvert() throws Exception {
        post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ouvrez votre service avant de vendre des billets."));

        Integer serviceId = ouvrirService();
        vendre();
        cloturer(serviceId);

        post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), receveur)
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Un seul service ouvert à la fois ; pas de nouveau service tant que le précédent n'est pas versé")
    void unServiceALaFois() throws Exception {
        Integer serviceId = ouvrirService();
        post("/api/services-receveur/ouvrir", null, receveur).andExpect(status().isBadRequest());
        cloturer(serviceId);
        post("/api/services-receveur/ouvrir", null, receveur)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Votre service précédent n'a pas encore été versé au caissier."));
        post("/api/services-receveur/" + serviceId + "/versement", versement(0, null), caissier).andExpect(status().isOk());
        ouvrirService();
    }

    @Test
    @DisplayName("R6 : chaque paiement est rattaché à l'agent et au service, en espèces")
    void paiementTrace() throws Exception {
        Integer serviceId = ouvrirService();
        Integer billetId = vendre();

        Paiement paiement = paiementRepository.findAll().stream()
                .filter(p -> p.getService() != null && p.getService().getId().longValue() == serviceId)
                .findFirst().orElseThrow();
        assertThat(paiement.getEncaissePar().getId()).isEqualTo(receveur.getId());
        assertThat(paiement.getModePaiement().name()).isEqualTo("ESPECES");
        assertThat(paiement.getStatut().name()).isEqualTo("ENCAISSE");
        assertThat(billetId).isNotNull();

        get("/api/services-receveur/en-cours", receveur)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreVentes").value(1))
                .andExpect(jsonPath("$.montantEncaisse").value(300.0));
    }

    @Test
    @DisplayName("R8 : versement exact → écart 0, service VERSE")
    void versementExact() throws Exception {
        Integer serviceId = ouvrirService();
        vendre();
        vendre();
        cloturer(serviceId);

        post("/api/services-receveur/" + serviceId + "/versement", versement(600, null), caissier)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VERSE"))
                .andExpect(jsonPath("$.montantEncaisse").value(600.0))
                .andExpect(jsonPath("$.montantRemis").value(600.0))
                .andExpect(jsonPath("$.ecart").value(0.0))
                .andExpect(jsonPath("$.recuParNomComplet").value(caissier.getPrenom() + " " + caissier.getNom()));

        post("/api/services-receveur/" + serviceId + "/versement", versement(600, null), caissier)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ce service a déjà été versé."));
    }

    @Test
    @DisplayName("R8 : un écart exige un commentaire et apparaît dans le rapport des écarts")
    void versementAvecEcart() throws Exception {
        Integer serviceId = ouvrirService();
        vendre();
        vendre();
        cloturer(serviceId);

        post("/api/services-receveur/" + serviceId + "/versement", versement(300, null), caissier)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Écart de -300.0 FCFA")));

        post("/api/services-receveur/" + serviceId + "/versement", versement(300, "Monnaie manquante"), caissier)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ecart").value(-300.0));

        get("/api/rapports/ecarts?du=" + JOUR + "&au=" + JOUR, creerAdmin())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ecart").value(-300.0))
                .andExpect(jsonPath("$[0].commentaire").value("Monnaie manquante"));
    }

    @Test
    @DisplayName("Le versement exige un service clôturé et un caissier")
    void conditionsDuVersement() throws Exception {
        Integer serviceId = ouvrirService();
        post("/api/services-receveur/" + serviceId + "/versement", versement(0, null), caissier)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Le service doit être clôturé avant le versement."));
        cloturer(serviceId);
        post("/api/services-receveur/" + serviceId + "/versement", versement(0, null), receveur)
                .andExpect(status().isForbidden());
        post("/api/services-receveur/" + serviceId + "/versement", """
                {"montantRemis":-5}""", caissier).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Un receveur ne clôture ni ne consulte le service d'un autre ; le caissier peut clôturer")
    void proprieteDuService() throws Exception {
        Integer serviceId = ouvrirService();
        Controleur autre = creerControleur();
        post("/api/services-receveur/" + serviceId + "/cloturer", null, autre).andExpect(status().isForbidden());
        get("/api/services-receveur/" + serviceId, autre).andExpect(status().isForbidden());
        post("/api/services-receveur/" + serviceId + "/cloturer", null, caissier).andExpect(status().isOk());
    }

    @Test
    @DisplayName("R7 : billet annulé exclu du montant attendu ; plus d'annulation après versement")
    void annulationEtVersement() throws Exception {
        Integer serviceId = ouvrirService();
        Integer billetAnnule = vendre();
        Integer billetGarde = vendre();
        post("/api/billets/" + billetAnnule + "/annuler", """
                {"motif":"Erreur de vente"}""", caissier).andExpect(status().isOk());
        cloturer(serviceId);

        post("/api/services-receveur/" + serviceId + "/versement", versement(300, null), caissier)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.montantEncaisse").value(300.0))
                .andExpect(jsonPath("$.ecart").value(0.0));

        post("/api/billets/" + billetGarde + "/annuler", """
                {"motif":"Trop tard"}""", caissier)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Impossible d'annuler : les espèces de ce service ont déjà été versées."));
    }

    @Test
    @DisplayName("Rapport du jour : recettes par agent et par ligne, abonnements, billets annulés")
    void rapportDesRecettes() throws Exception {
        ouvrirService();
        vendre();
        Integer annule = vendre();
        vendre();
        post("/api/billets/" + annule + "/annuler", """
                {"motif":"Erreur"}""", caissier).andExpect(status().isOk());

        activerOffreAbonnement(5000, 30);
        post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(creerPassager().getId()), caissier).andExpect(status().isCreated());

        get("/api/rapports/recettes?date=" + JOUR, caissier)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEncaisse").value(5600.0))
                .andExpect(jsonPath("$.nombreBillets").value(2))
                .andExpect(jsonPath("$.montantBillets").value(600.0))
                .andExpect(jsonPath("$.nombreAbonnements").value(1))
                .andExpect(jsonPath("$.montantAbonnements").value(5000.0))
                .andExpect(jsonPath("$.nombreBilletsAnnules").value(1))
                .andExpect(jsonPath("$.montantBilletsAnnules").value(300.0))
                .andExpect(jsonPath("$.parAgent.length()").value(2))
                .andExpect(jsonPath("$.parLigne.length()").value(1))
                .andExpect(jsonPath("$.parLigne[0].nombreBillets").value(2))
                .andExpect(jsonPath("$.parLigne[0].montant").value(600.0));

        get("/api/rapports/recettes?date=" + JOUR, receveur).andExpect(status().isForbidden());
        get("/api/rapports/ecarts?du=" + JOUR + "&au=" + JOUR, caissier).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("R6 : un paiement enregistré est immuable (toute modification est ignorée)")
    void paiementImmuable() throws Exception {
        ouvrirService();
        vendre();
        Paiement paiement = paiementRepository.findAll().get(0);
        Long id = paiement.getId();

        paiement.setMontant(1.0);
        paiementRepository.saveAndFlush(paiement);
        entityManager.clear();

        assertThat(paiementRepository.findById(id).orElseThrow().getMontant()).isEqualTo(300.0);
    }
}
