package tech.bassoum.malitrans.terrain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.model.Ligne;
import tech.bassoum.malitrans.domain.utilisateur.model.Administrateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;
import tech.bassoum.malitrans.support.PosSimule;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDateTime;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HorsLigneIntegrationTest extends AbstractIntegrationTest {

    private Administrateur admin;
    private PosSimule pos1;
    private PosSimule pos2;
    private Controleur receveur1;
    private Controleur receveur2;
    private Ligne ligne;
    private Affectation trajet1015; // 10:15 → 11:15
    private Affectation trajet1030; // 10:30 → 11:30

    @BeforeEach
    void terrain() throws Exception {
        admin = creerAdmin();
        pos1 = new PosSimule("P" + System.nanoTime() % 100000);
        pos2 = new PosSimule("Q" + System.nanoTime() % 100000);
        enroler(pos1);
        enroler(pos2);
        receveur1 = creerReceveurEnService();
        receveur2 = creerReceveurEnService();
        ligne = creerLigne(300);
        trajet1015 = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "10:15", "11:15");
        trajet1030 = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "10:30", "11:30");
        maintenant(10, 20);
    }

    // ------------------------------------------------------------------ helpers

    private void enroler(PosSimule pos) throws Exception {
        post("/api/admin/appareils", """
                {"code":"%s","libelle":"POS test","clePublique":"%s"}""".formatted(pos.code(), pos.clePublique()), admin)
                .andExpect(status().isCreated());
    }

    private String billetPos1(Affectation trajet, int heure, int minute) {
        return pos1.billet(pos1.prochainNumero(), trajet.getId(), trajet.getLigne().getId(), 300, JOUR.atTime(heure, minute));
    }

    private org.springframework.test.web.servlet.ResultActions syncVentes(PosSimule pos, Controleur receveur, String... qrs)
            throws Exception {
        StringBuilder ventes = new StringBuilder();
        for (String qr : qrs) {
            ventes.append(ventes.isEmpty() ? "" : ",").append("{\"qr\":\"").append(qr).append("\"}");
        }
        return post("/api/sync/ventes", """
                {"appareilCode":"%s","ventes":[%s]}""".formatted(pos.code(), ventes), receveur);
    }

    private org.springframework.test.web.servlet.ResultActions syncValidation(PosSimule pos, Controleur receveur, String idLocal,
                                                                               Affectation trajet, LocalDateTime quand, String qr)
            throws Exception {
        return post("/api/sync/validations", """
                {"appareilCode":"%s","validations":[{"idLocal":"%s","affectationId":%d,"dateValidation":"%s","qr":"%s"}]}
                """.formatted(pos.code(), idLocal, trajet.getId(), quand, qr), receveur);
    }

    private void interrompre(Affectation trajet) throws Exception {
        post("/api/trajets/" + trajet.getId() + "/interrompre", """
                {"description":"Panne moteur"}""", receveur1).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions anomaliesDuJour(boolean inclureResolues) throws Exception {
        return get("/api/rapports/anomalies?du=" + JOUR + "&au=" + JOUR + "&inclureResolues=" + inclureResolues, admin);
    }

    // ------------------------------------------------------------------ enrôlement et données embarquées

    @Test
    @DisplayName("Enrôlement : code unique, clé Ed25519 valide, réservé à l'admin ; révocation")
    void enrolement() throws Exception {
        post("/api/admin/appareils", """
                {"code":"%s","clePublique":"%s"}""".formatted(pos1.code(), pos1.clePublique()), admin)
                .andExpect(status().isBadRequest());
        post("/api/admin/appareils", """
                {"code":"ZZ99","clePublique":"pas-une-cle"}""", admin)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Clé publique invalide")));
        post("/api/admin/appareils", """
                {"code":"zz","clePublique":"%s"}""".formatted(pos1.clePublique()), admin)
                .andExpect(status().isBadRequest());
        post("/api/admin/appareils", """
                {"code":"ZZ98","clePublique":"%s"}""".formatted(pos1.clePublique()), receveur1)
                .andExpect(status().isForbidden());

        java.util.List<Integer> ids = lire(get("/api/admin/appareils", admin).andReturn(),
                "$[?(@.code == '" + pos2.code() + "')].id");
        Integer id = ids.get(0);
        post("/api/admin/appareils/" + id + "/revoquer", null, admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));
        get("/api/sync/donnees-embarquees?appareilCode=" + pos2.code(), receveur1).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Données embarquées : trajets du jour, clés publiques, délais, compteur de reprise")
    void donneesEmbarquees() throws Exception {
        get("/api/sync/donnees-embarquees?appareilCode=" + pos1.code(), receveur1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(JOUR.toString()))
                .andExpect(jsonPath("$.delaiTransfertMinutes").value(90))
                .andExpect(jsonPath("$.toleranceAvantDepartMinutes").value(15))
                .andExpect(jsonPath("$.clePubliqueServeur").isNotEmpty())
                .andExpect(jsonPath("$.dernierCompteur").value(0))
                .andExpect(jsonPath("$.appareils[*].code").value(hasItem(pos1.code())))
                .andExpect(jsonPath("$.trajets[*].id").value(hasItem(trajet1015.getId().intValue())));
        get("/api/sync/donnees-embarquees?appareilCode=INCONNU", receveur1).andExpect(status().isNotFound());
        get("/api/sync/donnees-embarquees?appareilCode=" + pos1.code(), creerCaissier()).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ ventes hors ligne

    @Test
    @DisplayName("Vente hors ligne : enregistrée, rattachée au service, idempotente au renvoi")
    void venteHorsLigne() throws Exception {
        String qr = billetPos1(trajet1015, 10, 20);

        syncVentes(pos1, receveur1, qr)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.crees").value(1))
                .andExpect(jsonPath("$.anomalies").value(0))
                .andExpect(jsonPath("$.resultats[0].reference").value("MLT-" + pos1.code() + "-1"));

        syncVentes(pos1, receveur1, qr)
                .andExpect(jsonPath("$.crees").value(0))
                .andExpect(jsonPath("$.dejaSynchronises").value(1));

        get("/api/billets/trajet/" + trajet1015.getId(), admin)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].horsLigne").value(true))
                .andExpect(jsonPath("$[0].qrCode").value(qr));
        get("/api/services-receveur/en-cours", receveur1)
                .andExpect(jsonPath("$.montantEncaisse").value(300.0));
        get("/api/sync/donnees-embarquees?appareilCode=" + pos1.code(), receveur1)
                .andExpect(jsonPath("$.dernierCompteur").value(1));
    }

    @Test
    @DisplayName("Rejets : signature falsifiée, autre appareil, numéro invalide, conflit de numérotation")
    void rejets() throws Exception {
        String authentique = billetPos1(trajet1015, 10, 20);
        String falsifie = authentique.replace("|300|", "|100|");
        String signeParPos2 = pos2.billet("MLT-" + pos2.code() + "-1", trajet1015.getId(), ligne.getId(), 300, JOUR.atTime(10, 20));
        String mauvaisNumero = pos1.billet("MLT-2030-ABCD", trajet1015.getId(), ligne.getId(), 300, JOUR.atTime(10, 20));

        syncVentes(pos1, receveur1, falsifie, signeParPos2, mauvaisNumero)
                .andExpect(jsonPath("$.rejetes").value(3))
                .andExpect(jsonPath("$.resultats[0].message").value("Signature du billet invalide."));

        syncVentes(pos1, receveur1, authentique).andExpect(jsonPath("$.crees").value(1));
        String memeNumeroAutreVente = pos1.billet("MLT-" + pos1.code() + "-1", trajet1030.getId(), ligne.getId(), 300, JOUR.atTime(10, 35));
        syncVentes(pos1, receveur1, memeNumeroAutreVente)
                .andExpect(jsonPath("$.rejetes").value(1))
                .andExpect(jsonPath("$.resultats[0].message").value(startsWith("Conflit")));
    }

    @Test
    @DisplayName("Anomalies de vente : hors fenêtre, sans service, montant différent — la vente reste enregistrée")
    void anomaliesDeVente() throws Exception {
        String horsFenetre = billetPos1(trajet1015, 12, 0);
        String montantFaux = pos1.billet(pos1.prochainNumero(), trajet1015.getId(), ligne.getId(), 250, JOUR.atTime(10, 20));
        syncVentes(pos1, receveur1, horsFenetre, montantFaux)
                .andExpect(jsonPath("$.crees").value(2))
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("VENTE_HORS_FENETRE")))
                .andExpect(jsonPath("$.resultats[1].anomalies").value(hasItem("MONTANT_DIFFERENT")));

        Controleur sansService = creerControleur();
        syncVentes(pos1, sansService, billetPos1(trajet1015, 10, 25))
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("VENTE_SANS_SERVICE")));

        anomaliesDuJour(false)
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].type").value(hasItem("MONTANT_DIFFERENT")));
    }

    // ------------------------------------------------------------------ transferts hors ligne

    @Test
    @DisplayName("R4 hors ligne : transfert après panne confirmé, sans anomalie, idempotent")
    void transfertConfirme() throws Exception {
        String qr = billetPos1(trajet1015, 10, 20);
        syncVentes(pos1, receveur1, qr).andExpect(jsonPath("$.crees").value(1));
        interrompre(trajet1015);

        syncValidation(pos2, receveur2, "v-1", trajet1030, JOUR.atTime(10, 40), qr)
                .andExpect(jsonPath("$.crees").value(1))
                .andExpect(jsonPath("$.anomalies").value(0));
        syncValidation(pos2, receveur2, "v-1", trajet1030, JOUR.atTime(10, 40), qr)
                .andExpect(jsonPath("$.dejaSynchronises").value(1));

        get("/api/trajets?aVenir=false&ligneId=" + ligne.getId(), admin)
                .andExpect(jsonPath("$[?(@.id == %d)].monteesControlees".formatted(trajet1030.getId())).value(1));
    }

    @Test
    @DisplayName("R4 hors ligne : transfert non justifié, délai dépassé, transfert multiple → anomalies")
    void transfertsSuspects() throws Exception {
        String sansPanne = billetPos1(trajet1015, 10, 20);
        syncVentes(pos1, receveur1, sansPanne);
        syncValidation(pos2, receveur2, "a", trajet1030, JOUR.atTime(10, 40), sansPanne)
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("TRANSFERT_NON_JUSTIFIE")));

        String trop_tard = billetPos1(trajet1015, 10, 16);
        syncVentes(pos1, receveur1, trop_tard);
        interrompre(trajet1015);
        Affectation trajetTardif = creerTrajet(ligne, creerVehicule(30, 20), creerChauffeur(), "11:30", "12:30");
        syncValidation(pos2, receveur2, "b", trajetTardif, JOUR.atTime(11, 50), trop_tard)
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("DELAI_TRANSFERT_DEPASSE")))
                .andExpect(jsonPath("$.resultats[0].anomalies").value(not(hasItem("TRANSFERT_NON_JUSTIFIE"))));

        String double_usage = billetPos1(trajet1015, 10, 18);
        syncVentes(pos1, receveur1, double_usage);
        syncValidation(pos2, receveur2, "c", trajet1030, JOUR.atTime(10, 40), double_usage)
                .andExpect(jsonPath("$.anomalies").value(0));
        syncValidation(pos1, receveur1, "d", trajetTardif, JOUR.atTime(11, 35), double_usage)
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("TRANSFERT_MULTIPLE")));
    }

    @Test
    @DisplayName("Billet transféré avant sa propre synchronisation : anomalie BILLET_INCONNU résolue à l'arrivée de la vente")
    void billetSynchroniseApresLeTransfert() throws Exception {
        interrompre(trajet1015);
        String qr = billetPos1(trajet1015, 10, 18);

        syncValidation(pos2, receveur2, "x", trajet1030, JOUR.atTime(10, 40), qr)
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("BILLET_INCONNU")));
        anomaliesDuJour(false).andExpect(jsonPath("$.length()").value(1));

        // Billet émis à 10:18, avant l'interruption de 10:20 : vente régulière, transfert justifié
        syncVentes(pos1, receveur1, qr)
                .andExpect(jsonPath("$.crees").value(1))
                .andExpect(jsonPath("$.anomalies").value(0));

        // BILLET_INCONNU est résolue et le contrôle du transfert, rejoué, ne trouve rien
        anomaliesDuJour(false).andExpect(jsonPath("$.length()").value(0));
        anomaliesDuJour(true)
                .andExpect(jsonPath("$[?(@.type == 'BILLET_INCONNU')].resolue").value(hasItem(true)));
    }

    // ------------------------------------------------------------------ abonnements

    @Test
    @DisplayName("Abonnement : QR signé à validité courte, montée hors ligne, partage et QR expiré détectés")
    void abonnementHorsLigne() throws Exception {
        activerOffreAbonnement(5000, 30);
        Passager abonne = creerPassager();
        String code = lire(post("/api/titres-transport/souscrire", """
                {"passagerId":%d}""".formatted(abonne.getId()), creerCaissier()).andReturn(), "$.codeTitre");

        get("/api/titres-transport/" + code + "/qr", creerPassager()).andExpect(status().isForbidden());
        String qr = lire(get("/api/titres-transport/" + code + "/qr", abonne)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qrCode").value(startsWith("MT1|A|" + code + "|")))
                .andExpect(jsonPath("$.expireLe").value(startsWith("2030-01-17T10:20")))
                .andReturn(), "$.qrCode");

        syncValidation(pos1, receveur1, "m1", trajet1015, JOUR.atTime(10, 20), qr)
                .andExpect(jsonPath("$.crees").value(1))
                .andExpect(jsonPath("$.anomalies").value(0));
        syncValidation(pos1, receveur1, "m2", trajet1015, JOUR.atTime(10, 22), qr)
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("ABONNEMENT_DEJA_PRESENTE")));
        syncValidation(pos1, receveur1, "m3", trajet1030, JOUR.plusDays(3).atTime(10, 35), qr)
                .andExpect(jsonPath("$.resultats[0].anomalies").value(hasItem("ABONNEMENT_INVALIDE")));
    }

    @Test
    @DisplayName("Vente en ligne : le billet porte un QR signé par le serveur, vérifiable avec sa clé publique")
    void qrServeurVerifiable() throws Exception {
        String qr = lire(post("/api/billets/acheter", """
                {"affectationId":%d}""".formatted(trajet1015.getId()), receveur1)
                .andExpect(status().isCreated()).andReturn(), "$.qrCode");
        String cle = lire(get("/api/sync/donnees-embarquees?appareilCode=" + pos1.code(), receveur1).andReturn(),
                "$.clePubliqueServeur");

        assertThat(qr).startsWith("MT1|B|MLT-").contains("|" + trajet1015.getId() + "|" + ligne.getId() + "|300|").contains("|SRV.");
        int point = qr.lastIndexOf('.');
        Signature verif = Signature.getInstance("Ed25519");
        verif.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(cle))));
        verif.update(qr.substring(0, point).getBytes(StandardCharsets.UTF_8));
        assertThat(verif.verify(Base64.getUrlDecoder().decode(qr.substring(point + 1)))).isTrue();
    }
}
