package tech.bassoum.malitrans.support;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.model.ConfigurationAbonnement;
import tech.bassoum.malitrans.domain.billetterie.repository.ConfigurationAbonnementRepository;
import tech.bassoum.malitrans.domain.exploitation.enums.StatutTrajet;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.model.Ligne;
import tech.bassoum.malitrans.domain.exploitation.repository.AffectationRepository;
import tech.bassoum.malitrans.domain.exploitation.repository.LigneRepository;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.paiement.model.ServiceReceveur;
import tech.bassoum.malitrans.domain.paiement.repository.ServiceReceveurRepository;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.enums.StatutUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.*;
import tech.bassoum.malitrans.domain.utilisateur.repository.UtilisateurRepository;
import tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule;
import tech.bassoum.malitrans.domain.vehicule.model.Vehicule;
import tech.bassoum.malitrans.domain.vehicule.repository.VehiculeRepository;
import tech.bassoum.malitrans.shared.security.JwtService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Base des tests d'intégration : contexte complet, MySQL Testcontainers, horloge figée,
 * rollback de chaque test (isolation des données).
 */
@SpringBootTest(properties = {"spring.jpa.show-sql=false"})
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, HorlogeTestConfig.class, RegistreApiConfig.class})
@Transactional
public abstract class AbstractIntegrationTest {

    /** Jour de référence de tous les scénarios : les trajets de test sont planifiés ce jour-là. */
    public static final LocalDate JOUR = LocalDate.of(2030, 1, 15);

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired protected MockMvc mockMvc;
    @Autowired protected HorlogeTest horloge;
    @Autowired protected JwtService jwtService;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected UtilisateurRepository utilisateurRepository;
    @Autowired protected LigneRepository ligneRepository;
    @Autowired protected VehiculeRepository vehiculeRepository;
    @Autowired protected AffectationRepository affectationRepository;
    @Autowired protected ConfigurationAbonnementRepository configurationAbonnementRepository;
    @Autowired protected ServiceReceveurRepository serviceReceveurRepository;

    @BeforeEach
    void reinitialiserHorloge() {
        maintenant(10, 0);
    }

    // ------------------------------------------------------------------ Temps

    protected void maintenant(int heure, int minute) {
        horloge.regler(JOUR.atTime(heure, minute));
    }

    // ------------------------------------------------------------------ HTTP

    protected ResultActions executer(MockHttpServletRequestBuilder requete, Utilisateur utilisateur) throws Exception {
        if (utilisateur != null) {
            requete.header("Authorization", "Bearer " + jwtService.generateToken(utilisateur));
        }
        return mockMvc.perform(requete);
    }

    protected ResultActions get(String url, Utilisateur utilisateur) throws Exception {
        return executer(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url), utilisateur);
    }

    protected ResultActions post(String url, String json, Utilisateur utilisateur) throws Exception {
        MockHttpServletRequestBuilder requete = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url);
        if (json != null) {
            requete.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return executer(requete, utilisateur);
    }

    protected ResultActions put(String url, String json, Utilisateur utilisateur) throws Exception {
        return executer(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)
                .contentType(MediaType.APPLICATION_JSON).content(json), utilisateur);
    }

    protected ResultActions patch(String url, String json, Utilisateur utilisateur) throws Exception {
        return executer(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(url)
                .contentType(MediaType.APPLICATION_JSON).content(json), utilisateur);
    }

    protected ResultActions delete(String url, Utilisateur utilisateur) throws Exception {
        return executer(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url), utilisateur);
    }

    protected static <T> T lire(MvcResult resultat, String cheminJson) throws Exception {
        return JsonPath.read(resultat.getResponse().getContentAsString(), cheminJson);
    }

    // ------------------------------------------------------------------ Données

    private static int suivant() {
        return SEQUENCE.incrementAndGet();
    }

    private <U extends Utilisateur> U completer(U u, RoleUtilisateur role, String prefixe) {
        int n = suivant();
        u.setNom("Test");
        u.setPrenom(prefixe + n);
        u.setEmail(prefixe.toLowerCase() + n + "@test.ml");
        u.setTelephone("+2237000" + String.format("%04d", n));
        u.setMotDePasse(passwordEncoder.encode("Secret123!"));
        u.setStatut(StatutUtilisateur.ACTIF);
        u.setRole(role);
        return u;
    }

    protected Passager creerPassager() {
        Passager p = completer(new Passager(), RoleUtilisateur.ROLE_PASSAGER, "Passager");
        return utilisateurRepository.save(p);
    }

    protected Controleur creerControleur() {
        Controleur c = completer(new Controleur(), RoleUtilisateur.ROLE_CONTROLEUR, "Controleur");
        c.setMatricule("CTR-" + suivant());
        return utilisateurRepository.save(c);
    }

    /** Receveur avec un service ouvert : prêt à vendre à bord (règle R8). */
    protected Controleur creerReceveurEnService() {
        Controleur receveur = creerControleur();
        serviceReceveurRepository.save(ServiceReceveur.builder()
                .receveur(receveur)
                .ouvertLe(JOUR.atTime(6, 0))
                .statut(StatutService.OUVERT)
                .build());
        return receveur;
    }

    protected Administrateur creerAdmin() {
        return utilisateurRepository.save(completer(new Administrateur(), RoleUtilisateur.ROLE_ADMIN, "Admin"));
    }

    protected Caissier creerCaissier() {
        Caissier c = completer(new Caissier(), RoleUtilisateur.ROLE_CAISSIER, "Caissier");
        c.setMatricule("CAI-" + suivant());
        return utilisateurRepository.save(c);
    }

    protected Chauffeur creerChauffeur() {
        Chauffeur c = completer(new Chauffeur(), RoleUtilisateur.ROLE_CHAUFFEUR, "Chauffeur");
        int n = suivant();
        c.setMatricule("CHF-" + n);
        c.setNumeroPermis("PERMIS-" + n);
        c.setCategoriePermis("D");
        c.setDateExpirationPermis(JOUR.plusYears(2));
        c.setSalaire(150000.0);
        return utilisateurRepository.save(c);
    }

    protected ResponsableFlotte creerResponsableFlotte() {
        ResponsableFlotte r = completer(new ResponsableFlotte(), RoleUtilisateur.RESPONSABLE_FLOTTE, "Flotte");
        r.setMatricule("FLT-" + suivant());
        return utilisateurRepository.save(r);
    }

    protected AgentExploitation creerAgentExploitation() {
        AgentExploitation a = completer(new AgentExploitation(), RoleUtilisateur.AGENT_EXPLOITATION, "Agent");
        a.setMatricule("AGT-" + suivant());
        return utilisateurRepository.save(a);
    }

    protected Ligne creerLigne(double tarif) {
        int n = suivant();
        return ligneRepository.save(Ligne.builder().numero("L-" + n).nom("Ligne test " + n).tarif(tarif).build());
    }

    protected Vehicule creerVehicule(int assis, int debout) {
        int n = suivant();
        return vehiculeRepository.save(Vehicule.builder()
                .numeroBus("BUS-" + n)
                .immatriculation("AA-" + n + "-ML")
                .capaciteAssise(assis)
                .capaciteDebout(debout)
                .etat(StatutVehicule.EN_SERVICE)
                .build());
    }

    /** Trajet planifié le jour de référence, entre les heures données. */
    protected Affectation creerTrajet(Ligne ligne, Vehicule vehicule, Chauffeur chauffeur, String debut, String fin) {
        return affectationRepository.save(Affectation.builder()
                .date(JOUR)
                .heureDebut(LocalTime.parse(debut))
                .heureFin(LocalTime.parse(fin))
                .statut(StatutTrajet.PLANIFIE)
                .ligne(ligne)
                .vehicule(vehicule)
                .chauffeur(chauffeur)
                .build());
    }

    /** Trajet de 10h00 à 11h00 sur une nouvelle ligne à 300 FCFA. */
    protected Affectation creerTrajetStandard() {
        return creerTrajet(creerLigne(300), creerVehicule(30, 20), creerChauffeur(), "10:00", "11:00");
    }

    protected void activerOffreAbonnement(double prix, int dureeJours) {
        configurationAbonnementRepository.save(ConfigurationAbonnement.builder()
                .libelle("Pass test").prix(prix).dureeJours(dureeJours).actif(true)
                .dateModification(LocalDateTime.of(JOUR, LocalTime.of(8, 0)))
                .build());
    }
}
