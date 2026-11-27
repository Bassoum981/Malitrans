package tech.bassoum.malitrans.domain.rapport.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation;
import tech.bassoum.malitrans.domain.billetterie.repository.ValidationRepository;
import tech.bassoum.malitrans.domain.exploitation.dto.TrajetResponseDto;
import tech.bassoum.malitrans.domain.exploitation.enums.StatutTrajet;
import tech.bassoum.malitrans.domain.exploitation.service.TrajetService;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.paiement.model.ServiceReceveur;
import tech.bassoum.malitrans.domain.paiement.model.Versement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.paiement.repository.ServiceReceveurRepository;
import tech.bassoum.malitrans.domain.paiement.repository.VersementRepository;
import tech.bassoum.malitrans.domain.rapport.dto.RapportRecettesDto;
import tech.bassoum.malitrans.domain.rapport.dto.TableauDeBordDto;
import tech.bassoum.malitrans.domain.rapport.dto.TableauDeBordDto.*;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;
import tech.bassoum.malitrans.domain.terrain.model.Anomalie;
import tech.bassoum.malitrans.domain.terrain.repository.AnomalieRepository;
import tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule;
import tech.bassoum.malitrans.domain.vehicule.repository.VehiculeRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Agrège en une seule réponse les indicateurs d'une journée (recettes, exploitation, fréquentation, caisse, audit). */
@Service
@RequiredArgsConstructor
public class TableauDeBordService {

    private static final int TRAJETS_LES_PLUS_CHARGES = 5;
    private static final int JOURS_TENDANCE = 7;

    private final Clock clock;
    private final RapportService rapportService;
    private final TrajetService trajetService;
    private final ValidationRepository validationRepository;
    private final ServiceReceveurRepository serviceRepository;
    private final VersementRepository versementRepository;
    private final PaiementRepository paiementRepository;
    private final AnomalieRepository anomalieRepository;
    private final VehiculeRepository vehiculeRepository;

    @Transactional(readOnly = true)
    public TableauDeBordDto calculer(LocalDate date) {
        LocalDateTime debut = date.atStartOfDay();
        LocalDateTime fin = date.plusDays(1).atStartOfDay();
        List<TrajetResponseDto> trajets = trajetService.rechercher(null, date, false);

        return new TableauDeBordDto(
                date,
                LocalDateTime.now(clock),
                recettes(date),
                exploitation(trajets),
                frequentation(date, trajets),
                remplissage(trajets),
                caisse(debut, fin),
                anomalies(debut, fin),
                flotte(),
                tendance(date)
        );
    }

    private Recettes recettes(LocalDate date) {
        RapportRecettesDto jour = rapportService.recettesDuJour(date);
        double veille = rapportService.recettesDuJour(date.minusDays(1)).totalEncaisse();
        Double variation = veille > 0 ? arrondi((jour.totalEncaisse() - veille) / veille * 100) : null;
        return new Recettes(jour.totalEncaisse(), jour.nombreBillets(), jour.montantBillets(), jour.nombreAbonnements(),
                jour.montantAbonnements(), jour.nombreBilletsAnnules(), jour.montantBilletsAnnules(), variation);
    }

    private Exploitation exploitation(List<TrajetResponseDto> trajets) {
        Map<StatutTrajet, Long> parStatut = new EnumMap<>(StatutTrajet.class);
        for (StatutTrajet s : StatutTrajet.values()) {
            parStatut.put(s, 0L);
        }
        trajets.forEach(t -> parStatut.merge(t.statut(), 1L, Long::sum));
        List<TrajetResume> interrompus = trajets.stream()
                .filter(t -> t.statut() == StatutTrajet.INTERROMPU)
                .map(TableauDeBordService::resume)
                .toList();
        return new Exploitation(trajets.size(), parStatut, interrompus);
    }

    private Frequentation frequentation(LocalDate date, List<TrajetResponseDto> trajets) {
        // Billets par ligne (depuis les trajets), montées contrôlées par ligne et par type
        Map<String, String> noms = new TreeMap<>();
        Map<String, long[]> compteurs = new TreeMap<>(); // [billets, abonnés, transferts]
        for (TrajetResponseDto t : trajets) {
            noms.putIfAbsent(t.ligneNumero(), t.ligneNom());
            compteurs.computeIfAbsent(t.ligneNumero(), k -> new long[3])[0] += t.billetsVendus();
        }
        for (Object[] l : validationRepository.monteesParLigneEtType(date)) {
            int i = l[1] == TypeValidation.MONTEE_ABONNE ? 1 : 2;
            compteurs.computeIfAbsent((String) l[0], k -> new long[3])[i] += ((Number) l[2]).longValue();
        }
        List<FrequentationLigne> parLigne = compteurs.entrySet().stream()
                .map(e -> new FrequentationLigne(e.getKey(), noms.get(e.getKey()), e.getValue()[0], e.getValue()[1],
                        e.getValue()[2], e.getValue()[0] + e.getValue()[1] + e.getValue()[2]))
                .toList();
        long billets = parLigne.stream().mapToLong(FrequentationLigne::billets).sum();
        long abonnes = parLigne.stream().mapToLong(FrequentationLigne::monteesAbonnes).sum();
        long transferts = parLigne.stream().mapToLong(FrequentationLigne::transferts).sum();
        return new Frequentation(billets + abonnes + transferts, billets, abonnes, transferts,
                validationRepository.abonnesDistincts(date), parLigne);
    }

    private Remplissage remplissage(List<TrajetResponseDto> trajets) {
        Map<String, String> noms = new TreeMap<>();
        Map<String, long[]> parLigne = new TreeMap<>(); // [trajets, capacité, montées]
        long capaciteTotale = 0;
        long monteesTotales = 0;
        for (TrajetResponseDto t : trajets) {
            long montees = t.billetsVendus() + t.monteesControlees();
            noms.putIfAbsent(t.ligneNumero(), t.ligneNom());
            long[] c = parLigne.computeIfAbsent(t.ligneNumero(), k -> new long[3]);
            c[0]++;
            c[1] += t.capaciteTotale();
            c[2] += montees;
            capaciteTotale += t.capaciteTotale();
            monteesTotales += montees;
        }
        List<RemplissageLigne> lignes = parLigne.entrySet().stream()
                .map(e -> new RemplissageLigne(e.getKey(), noms.get(e.getKey()), e.getValue()[0], e.getValue()[1],
                        e.getValue()[2], taux(e.getValue()[2], e.getValue()[1])))
                .toList();
        List<TrajetResume> plusCharges = trajets.stream()
                .map(TableauDeBordService::resume)
                .sorted(Comparator.comparingDouble(TrajetResume::tauxMontees).reversed())
                .limit(TRAJETS_LES_PLUS_CHARGES)
                .toList();
        return new Remplissage(taux(monteesTotales, capaciteTotale), trajets.stream().filter(TrajetResponseDto::surcharge).count(),
                lignes, plusCharges);
    }

    private Caisse caisse(LocalDateTime debut, LocalDateTime fin) {
        List<ServiceReceveur> aVerser = serviceRepository.findByStatutOrderByClotureLeAsc(StatutService.CLOTURE);
        double montantAVerser = aVerser.stream()
                .mapToDouble(s -> ((Number) paiementRepository.totalEncaisseParService(s.getId(), StatutBillet.ANNULE).get(0)[1]).doubleValue())
                .sum();
        List<Versement> versements = versementRepository.entre(debut, fin);
        List<Versement> ecarts = versements.stream().filter(v -> v.getEcart() != 0).toList();
        return new Caisse(
                serviceRepository.countByStatut(StatutService.OUVERT),
                aVerser.size(),
                montantAVerser,
                versements.size(),
                versements.stream().mapToDouble(Versement::getMontantRemis).sum(),
                ecarts.size(),
                ecarts.stream().mapToDouble(Versement::getEcart).sum());
    }

    private Anomalies anomalies(LocalDateTime debut, LocalDateTime fin) {
        Map<TypeAnomalie, Long> parType = new EnumMap<>(TypeAnomalie.class);
        List<Anomalie> nonResolues = anomalieRepository.entre(debut, fin, false);
        nonResolues.forEach(a -> parType.merge(a.getType(), 1L, Long::sum));
        return new Anomalies(nonResolues.size(), parType);
    }

    private Map<StatutVehicule, Long> flotte() {
        Map<StatutVehicule, Long> parEtat = new EnumMap<>(StatutVehicule.class);
        for (StatutVehicule s : StatutVehicule.values()) {
            parEtat.put(s, 0L);
        }
        for (Object[] l : vehiculeRepository.compterParEtat()) {
            parEtat.put((StatutVehicule) l[0], ((Number) l[1]).longValue());
        }
        return parEtat;
    }

    private List<PointTendance> tendance(LocalDate date) {
        List<PointTendance> points = new ArrayList<>();
        for (int i = JOURS_TENDANCE - 1; i >= 0; i--) {
            LocalDate jour = date.minusDays(i);
            RapportRecettesDto r = rapportService.recettesDuJour(jour);
            long montees = trajetService.rechercher(null, jour, false).stream()
                    .mapToLong(t -> t.billetsVendus() + t.monteesControlees()).sum();
            points.add(new PointTendance(jour, r.totalEncaisse(), r.nombreBillets(), montees));
        }
        return points;
    }

    private static TrajetResume resume(TrajetResponseDto t) {
        long montees = t.billetsVendus() + t.monteesControlees();
        return new TrajetResume(t.id(), t.ligneNumero(), t.heureDebut(), t.heureFin(), t.immatriculation(), t.statut(),
                t.capaciteTotale(), montees, taux(montees, t.capaciteTotale()), t.surcharge());
    }

    private static double taux(long montees, long capacite) {
        return capacite > 0 ? arrondi(montees * 100.0 / capacite) : 0.0;
    }

    private static double arrondi(double valeur) {
        return Math.round(valeur * 10) / 10.0;
    }
}
