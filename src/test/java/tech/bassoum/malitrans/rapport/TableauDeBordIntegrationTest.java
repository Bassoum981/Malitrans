package tech.bassoum.malitrans.rapport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.model.Ligne;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;
import tech.bassoum.malitrans.domain.terrain.model.Anomalie;
import tech.bassoum.malitrans.domain.terrain.repository.AnomalieRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Administrateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Caissier;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Scénario de la journée (10:20) :
 * - trajet 1 (10:00, bus de 2 places) : 5 billets valides → surcharge 250 % ;
 * - trajet 2 (10:15, 50 places) : 1 billet annulé, 1 montée d'abonné, puis interrompu ;
 * - trajet 3 (12:00, 50 places) : planifié, vide ;
 * - 1 abonnement à 5 000 FCFA ; 1 service clôturé à verser (300) ; 1 versement avec écart de -100 ; 1 anomalie.
 */
class TableauDeBordIntegrationTest extends AbstractIntegrationTest {

    @Autowired AnomalieRepository anomalieRepository;

    private Administrateur admin;
    private Caissier caissier;
    private Affectation trajet1;

    @BeforeEach
    void journee() throws Exception {
        admin = creerAdmin();
        caissier = creerCaissier();
        Ligne ligne = creerLigne(300);
        trajet1 = creerTrajet(ligne, creerVehicule(1, 1), creerChauffeur(), "10:00", "11:00");
        Affectation trajet2 = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "10:15", "11:15");
        creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "12:00", "13:00");
        maintenant(10, 20);

        Controleur receveur1 = creerReceveurEnService();
        for (int i = 0; i < 3; i++) {
            vendre(trajet1, receveur1);
        }
        Integer annule = vendre(trajet2, receveur1);
        post("/api/billets/" + annule + "/annuler", """
                {"motif":"Erreur"}""", caissier).andExpect(status().isOk());

        // Receveur 2 : service clôturé, pas encore versé (300 FCFA attendus)
        Controleur receveur2 = creerControleur();
        Integer service2 = lire(post("/api/services-receveur/ouvrir", null, receveur2).andReturn(), "$.id");
        vendre(trajet1, receveur2);
        post("/api/services-receveur/" + service2 + "/cloturer", null, receveur2).andExpect(status().isOk());

        // Receveur 3 : versement avec un manque de 100 FCFA
        Controleur receveur3 = creerControleur();
        Integer service3 = lire(post("/api/services-receveur/ouvrir", null, receveur3).andReturn(), "$.id");
        vendre(trajet1, receveur3);
        post("/api/services-receveur/" + service3 + "/cloturer", null, receveur3).andExpect(status().isOk());
        post("/api/services-receveur/" + service3 + "/versement", """
                {"montantRemis":200,"commentaire":"Manque"}""", caissier).andExpect(status().isOk());

        // Abonnement vendu puis présenté sur le trajet 2, ensuite interrompu
        activerOffreAbonnement(5000, 30);
        String code = lire(post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(creerPassager().getId()), caissier).andReturn(), "$.codeTitre");
        post("/api/titres-transport/controler/" + code + "?affectationId=" + trajet2.getId(), null, receveur1)
                .andExpect(status().isOk());
        post("/api/trajets/" + trajet2.getId() + "/interrompre", """
                {"description":"Panne"}""", receveur1).andExpect(status().isOk());

        anomalieRepository.save(Anomalie.builder().type(TypeAnomalie.MONTANT_DIFFERENT).description("Test")
                .detecteeLe(JOUR.atTime(10, 20)).agent(receveur1).build());
    }

    private Integer vendre(Affectation trajet, Controleur receveur) throws Exception {
        return lire(post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet.getId()), receveur)
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    @Test
    @DisplayName("Tableau de bord : recettes, exploitation, fréquentation, remplissage, caisse, anomalies, flotte, tendance")
    void indicateurs() throws Exception {
        get("/api/rapports/tableau-de-bord?date=" + JOUR, admin)
                .andExpect(status().isOk())
                // Recettes : 5 billets valides (1 500) + 1 abonnement (5 000), 1 billet annulé
                .andExpect(jsonPath("$.recettes.totalEncaisse").value(6500.0))
                .andExpect(jsonPath("$.recettes.nombreBillets").value(5))
                .andExpect(jsonPath("$.recettes.nombreAbonnements").value(1))
                .andExpect(jsonPath("$.recettes.nombreBilletsAnnules").value(1))
                .andExpect(jsonPath("$.recettes.variationVeillePourcent").value(nullValue()))
                // Exploitation
                .andExpect(jsonPath("$.exploitation.nombreTrajets").value(3))
                .andExpect(jsonPath("$.exploitation.trajetsParStatut.PLANIFIE").value(2))
                .andExpect(jsonPath("$.exploitation.trajetsParStatut.INTERROMPU").value(1))
                .andExpect(jsonPath("$.exploitation.trajetsInterrompus.length()").value(1))
                // Fréquentation : 5 billets + 1 abonné
                .andExpect(jsonPath("$.frequentation.totalMontees").value(6))
                .andExpect(jsonPath("$.frequentation.billets").value(5))
                .andExpect(jsonPath("$.frequentation.monteesAbonnes").value(1))
                .andExpect(jsonPath("$.frequentation.abonnesDistincts").value(1))
                .andExpect(jsonPath("$.frequentation.parLigne.length()").value(1))
                // Remplissage : 6 montées / 102 places ; trajet 1 à 250 %
                .andExpect(jsonPath("$.remplissage.tauxMoyen").value(5.9))
                .andExpect(jsonPath("$.remplissage.trajetsEnSurcharge").value(1))
                .andExpect(jsonPath("$.remplissage.trajetsLesPlusCharges[0].id").value(trajet1.getId()))
                .andExpect(jsonPath("$.remplissage.trajetsLesPlusCharges[0].tauxMontees").value(250.0))
                // Caisse
                .andExpect(jsonPath("$.caisse.servicesOuverts").value(1))
                .andExpect(jsonPath("$.caisse.servicesAVerser").value(1))
                .andExpect(jsonPath("$.caisse.montantAVerser").value(300.0))
                .andExpect(jsonPath("$.caisse.versementsDuJour").value(1))
                .andExpect(jsonPath("$.caisse.montantVerse").value(200.0))
                .andExpect(jsonPath("$.caisse.nombreEcarts").value(1))
                .andExpect(jsonPath("$.caisse.totalEcarts").value(-100.0))
                // Audit et flotte
                .andExpect(jsonPath("$.anomalies.nonResolues").value(1))
                .andExpect(jsonPath("$.anomalies.parType.MONTANT_DIFFERENT").value(1))
                .andExpect(jsonPath("$.flotte.EN_SERVICE").value(2))
                .andExpect(jsonPath("$.flotte.EN_PANNE").value(1))
                // Tendance sur 7 jours, du plus ancien au jour demandé
                .andExpect(jsonPath("$.tendance7Jours.length()").value(7))
                .andExpect(jsonPath("$.tendance7Jours[6].date").value(JOUR.toString()))
                .andExpect(jsonPath("$.tendance7Jours[6].totalEncaisse").value(6500.0))
                .andExpect(jsonPath("$.tendance7Jours[6].montees").value(6))
                .andExpect(jsonPath("$.tendance7Jours[0].totalEncaisse").value(0.0));
    }

    @Test
    @DisplayName("Tableau de bord et exports réservés à l'admin")
    void acces() throws Exception {
        get("/api/rapports/tableau-de-bord", caissier).andExpect(status().isForbidden());
        get("/api/rapports/exports/ventes.csv?du=" + JOUR + "&au=" + JOUR, caissier).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Export des ventes : CSV Excel (BOM, « ; »), billets et abonnements triés par date")
    void exportVentes() throws Exception {
        MvcResult r = get("/api/rapports/exports/ventes.csv?du=" + JOUR + "&au=" + JOUR, admin)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"malitrans-ventes-" + JOUR + "-" + JOUR + ".csv\""))
                .andReturn();
        String csv = new String(r.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        String[] lignes = csv.split("\r\n");

        assertThat(csv).startsWith("﻿date;type;reference;ligne;");
        assertThat(lignes).hasSize(1 + 7); // en-tête + 6 billets (dont 1 annulé) + 1 abonnement
        assertThat(csv).contains(";ABONNEMENT;PASS-").contains(";ANNULE;").contains(";Erreur");
    }

    @Test
    @DisplayName("Exports des versements et des validations ; période et type contrôlés")
    void autresExports() throws Exception {
        String versements = new String(get("/api/rapports/exports/versements.csv?du=" + JOUR + "&au=" + JOUR, admin)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(versements.split("\r\n")).hasSize(2);
        assertThat(versements).contains(";300;200;-100;Manque;");

        String validations = new String(get("/api/rapports/exports/validations.csv?du=" + JOUR + "&au=" + JOUR, admin)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(validations.split("\r\n")).hasSize(2);
        assertThat(validations).contains(";MONTEE_ABONNE;PASS-");

        get("/api/rapports/exports/ventes.csv?du=" + JOUR + "&au=" + JOUR.plusDays(100), admin).andExpect(status().isBadRequest());
        get("/api/rapports/exports/inconnu.csv?du=" + JOUR + "&au=" + JOUR, admin).andExpect(status().isNotFound());
    }
}
