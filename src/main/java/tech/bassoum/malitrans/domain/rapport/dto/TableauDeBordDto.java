package tech.bassoum.malitrans.domain.rapport.dto;

import tech.bassoum.malitrans.domain.exploitation.enums.StatutTrajet;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;
import tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * Indicateurs d'une journée d'exploitation, prêts à afficher dans le back-office.
 * Les montées = billets valides + montées contrôlées (abonnés, transferts). Le « taux de montées »
 * rapporte les montées à la capacité du bus : en urbain, il peut dépasser 100 % grâce à la rotation des passagers.
 */
public record TableauDeBordDto(
        LocalDate date,
        LocalDateTime genereLe,
        Recettes recettes,
        Exploitation exploitation,
        Frequentation frequentation,
        Remplissage remplissage,
        Caisse caisse,
        Anomalies anomalies,
        Map<StatutVehicule, Long> flotte,
        List<PointTendance> tendance7Jours
) {
    /** @param variationVeillePourcent évolution du total encaissé par rapport à la veille (null si la veille est à 0) */
    public record Recettes(double totalEncaisse, long nombreBillets, double montantBillets, long nombreAbonnements,
                           double montantAbonnements, long nombreBilletsAnnules, double montantBilletsAnnules,
                           Double variationVeillePourcent) {}

    public record Exploitation(long nombreTrajets, Map<StatutTrajet, Long> trajetsParStatut, List<TrajetResume> trajetsInterrompus) {}

    public record TrajetResume(Long id, String ligneNumero, LocalTime heureDebut, LocalTime heureFin, String immatriculation,
                               StatutTrajet statut, int capacite, long montees, double tauxMontees, boolean surcharge) {}

    public record Frequentation(long totalMontees, long billets, long monteesAbonnes, long transferts, long abonnesDistincts,
                                List<FrequentationLigne> parLigne) {}

    public record FrequentationLigne(String ligneNumero, String ligneNom, long billets, long monteesAbonnes, long transferts, long total) {}

    /** @param tauxMoyen montées totales / capacité totale des trajets du jour (en %) */
    public record Remplissage(double tauxMoyen, long trajetsEnSurcharge, List<RemplissageLigne> parLigne,
                              List<TrajetResume> trajetsLesPlusCharges) {}

    public record RemplissageLigne(String ligneNumero, String ligneNom, long trajets, long capacite, long montees, double taux) {}

    public record Caisse(long servicesOuverts, long servicesAVerser, double montantAVerser, long versementsDuJour,
                         double montantVerse, long nombreEcarts, double totalEcarts) {}

    public record Anomalies(long nonResolues, Map<TypeAnomalie, Long> parType) {}

    public record PointTendance(LocalDate date, double totalEncaisse, long nombreBillets, long montees) {}
}
