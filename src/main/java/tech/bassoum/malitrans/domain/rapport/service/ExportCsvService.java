package tech.bassoum.malitrans.domain.rapport.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;
import tech.bassoum.malitrans.domain.billetterie.model.TitreTransport;
import tech.bassoum.malitrans.domain.billetterie.model.Validation;
import tech.bassoum.malitrans.domain.billetterie.repository.BilletRepository;
import tech.bassoum.malitrans.domain.billetterie.repository.TitreTransportRepository;
import tech.bassoum.malitrans.domain.billetterie.repository.ValidationRepository;
import tech.bassoum.malitrans.domain.paiement.model.Versement;
import tech.bassoum.malitrans.domain.paiement.repository.VersementRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.web.Csv;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Exports CSV pour la comptabilité et l'audit (période de 92 jours maximum). */
@Service
@RequiredArgsConstructor
public class ExportCsvService {

    public static final int JOURS_MAX = 92;

    private final BilletRepository billetRepository;
    private final TitreTransportRepository titreRepository;
    private final VersementRepository versementRepository;
    private final ValidationRepository validationRepository;

    /** Ventes de billets et d'abonnements, dans l'ordre chronologique. */
    @Transactional(readOnly = true)
    public byte[] ventes(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        Csv csv = new Csv(List.of("date", "type", "reference", "ligne", "trajet_id", "depart", "bus", "montant_fcfa",
                "statut", "agent", "service_id", "appareil", "hors_ligne", "motif_annulation"));

        Stream<Object[]> billets = billetRepository.pourExport(du.atStartOfDay(), au.plusDays(1).atStartOfDay()).stream()
                .map(this::ligneBillet);
        Stream<Object[]> abonnements = titreRepository.vendusEntre(du.atStartOfDay(), au.plusDays(1).atStartOfDay()).stream()
                .map(this::ligneAbonnement);
        Stream.concat(billets, abonnements)
                .sorted(Comparator.comparing(l -> (LocalDateTime) l[0]))
                .forEach(csv::ligne);
        return csv.octets();
    }

    @Transactional(readOnly = true)
    public byte[] versements(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        Csv csv = new Csv(List.of("date_versement", "service_id", "receveur", "ouvert_le", "cloture_le",
                "montant_attendu_fcfa", "montant_remis_fcfa", "ecart_fcfa", "commentaire", "recu_par"));
        for (Versement v : versementRepository.entre(du.atStartOfDay(), au.plusDays(1).atStartOfDay())) {
            csv.ligne(v.getDateVersement(), v.getService().getId(), nom(v.getService().getReceveur()),
                    v.getService().getOuvertLe(), v.getService().getClotureLe(), entier(v.getMontantAttendu()),
                    entier(v.getMontantRemis()), entier(v.getEcart()), v.getCommentaire(), nom(v.getRecuPar()));
        }
        return csv.octets();
    }

    @Transactional(readOnly = true)
    public byte[] validations(LocalDate du, LocalDate au) {
        verifierPeriode(du, au);
        Csv csv = new Csv(List.of("date", "type", "reference", "ligne", "trajet_id", "depart", "agent", "appareil", "hors_ligne"));
        for (Validation v : validationRepository.pourExport(du.atStartOfDay(), au.plusDays(1).atStartOfDay())) {
            String reference = v.getReferenceExterne() != null ? v.getReferenceExterne()
                    : v.getBillet() != null ? v.getBillet().getNumeroBillet()
                    : v.getTitreTransport() != null ? v.getTitreTransport().getCodeTitre() : null;
            csv.ligne(v.getDateValidation(), v.getType(), reference, v.getAffectation().getLigne().getNumero(),
                    v.getAffectation().getId(), v.getAffectation().getHeureDebut(), nom(v.getAgent()), v.getAppareilCode(),
                    ouiNon(v.getHorsLigne()));
        }
        return csv.octets();
    }

    private Object[] ligneBillet(Billet b) {
        return new Object[]{b.getDateEmission(), "BILLET", b.getNumeroBillet(), b.getAffectation().getLigne().getNumero(),
                b.getAffectation().getId(), b.getAffectation().getHeureDebut(), b.getAffectation().getVehicule().getImmatriculation(),
                entier(b.getPaiement().getMontant()), b.getStatut(), nom(b.getVendeur()),
                b.getPaiement().getService() != null ? b.getPaiement().getService().getId() : null,
                b.getAppareilCode(), ouiNon(b.getHorsLigne()), b.getMotifAnnulation()};
    }

    private Object[] ligneAbonnement(TitreTransport t) {
        return new Object[]{t.getPaiement().getDate(), "ABONNEMENT", t.getCodeTitre(), null, null, null, null,
                entier(t.getPaiement().getMontant()), t.getStatut(), nom(t.getPaiement().getEncaissePar()), null, null, "non", null};
    }

    private static void verifierPeriode(LocalDate du, LocalDate au) {
        if (au.isBefore(du)) {
            throw new BusinessException("La date de fin doit être postérieure ou égale à la date de début.");
        }
        if (ChronoUnit.DAYS.between(du, au) >= JOURS_MAX) {
            throw new BusinessException("Période trop longue : " + JOURS_MAX + " jours maximum par export.");
        }
    }

    private static String nom(Utilisateur u) {
        return u != null ? u.getPrenom() + " " + u.getNom() : null;
    }

    private static Long entier(Double montant) {
        return montant != null ? Math.round(montant) : null;
    }

    private static String ouiNon(Boolean valeur) {
        return Boolean.TRUE.equals(valeur) ? "oui" : "non";
    }
}
