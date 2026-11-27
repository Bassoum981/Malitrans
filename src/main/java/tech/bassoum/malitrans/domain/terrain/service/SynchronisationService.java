package tech.bassoum.malitrans.domain.terrain.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutTitreTransport;
import tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;
import tech.bassoum.malitrans.domain.billetterie.model.TitreTransport;
import tech.bassoum.malitrans.domain.billetterie.model.Validation;
import tech.bassoum.malitrans.domain.billetterie.repository.BilletRepository;
import tech.bassoum.malitrans.domain.billetterie.repository.TitreTransportRepository;
import tech.bassoum.malitrans.domain.billetterie.repository.ValidationRepository;
import tech.bassoum.malitrans.domain.billetterie.service.QrCodeService;
import tech.bassoum.malitrans.domain.billetterie.service.QrCodeService.QrDecode;
import tech.bassoum.malitrans.domain.billetterie.service.QrCodeService.TypeQr;
import tech.bassoum.malitrans.domain.exploitation.enums.StatutTrajet;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.repository.AffectationRepository;
import tech.bassoum.malitrans.domain.exploitation.service.HoraireTrajetService;
import tech.bassoum.malitrans.domain.paiement.enums.ModePaiement;
import tech.bassoum.malitrans.domain.paiement.enums.StatutPaiement;
import tech.bassoum.malitrans.domain.paiement.enums.TypePaiement;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;
import tech.bassoum.malitrans.domain.paiement.model.ServiceReceveur;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.paiement.repository.ServiceReceveurRepository;
import tech.bassoum.malitrans.domain.terrain.dto.*;
import tech.bassoum.malitrans.domain.terrain.enums.ResultatSynchro;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;
import tech.bassoum.malitrans.domain.terrain.model.Anomalie;
import tech.bassoum.malitrans.domain.terrain.model.Appareil;
import tech.bassoum.malitrans.domain.terrain.repository.AnomalieRepository;
import tech.bassoum.malitrans.domain.terrain.repository.AppareilRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.domain.utilisateur.repository.PassagerRepository;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Synchronisation des terminaux hors ligne (règle R10). Principes :
 * - idempotence : un lot peut être renvoyé sans créer de doublon ;
 * - une vente signée par l'appareil est toujours enregistrée (l'argent a été encaissé) ;
 * - les irrégularités deviennent des anomalies attribuées à l'agent, rien n'est annulé après coup ;
 * - seules les données invalides ou falsifiées (signature, appareil, trajet inconnu) sont rejetées.
 */
@Service
public class SynchronisationService {

    private static final Pattern NUMERO_HORS_LIGNE = Pattern.compile("^MLT-([A-Z0-9]{2,8})-(\\d{1,12})$");

    private final Clock clock;
    private final long delaiTransfertMinutes;
    private final AppareilRepository appareilRepository;
    private final AnomalieRepository anomalieRepository;
    private final BilletRepository billetRepository;
    private final ValidationRepository validationRepository;
    private final TitreTransportRepository titreRepository;
    private final AffectationRepository affectationRepository;
    private final PaiementRepository paiementRepository;
    private final ServiceReceveurRepository serviceRepository;
    private final PassagerRepository passagerRepository;
    private final QrCodeService qrCodeService;
    private final HoraireTrajetService horaireTrajetService;

    public SynchronisationService(Clock clock,
                                  @Value("${malitrans.billetterie.delai-transfert-hors-ligne-minutes}") long delaiTransfertMinutes,
                                  AppareilRepository appareilRepository, AnomalieRepository anomalieRepository,
                                  BilletRepository billetRepository, ValidationRepository validationRepository,
                                  TitreTransportRepository titreRepository, AffectationRepository affectationRepository,
                                  PaiementRepository paiementRepository, ServiceReceveurRepository serviceRepository,
                                  PassagerRepository passagerRepository, QrCodeService qrCodeService,
                                  HoraireTrajetService horaireTrajetService) {
        this.clock = clock;
        this.delaiTransfertMinutes = delaiTransfertMinutes;
        this.appareilRepository = appareilRepository;
        this.anomalieRepository = anomalieRepository;
        this.billetRepository = billetRepository;
        this.validationRepository = validationRepository;
        this.titreRepository = titreRepository;
        this.affectationRepository = affectationRepository;
        this.paiementRepository = paiementRepository;
        this.serviceRepository = serviceRepository;
        this.passagerRepository = passagerRepository;
        this.qrCodeService = qrCodeService;
        this.horaireTrajetService = horaireTrajetService;
    }

    public long delaiTransfertMinutes() {
        return delaiTransfertMinutes;
    }

    // ================================================================== Ventes

    @Transactional
    public SyncReponseDto synchroniserVentes(SyncVentesRequestDto request, Utilisateur receveur) {
        Appareil appareil = trouverAppareil(request.appareilCode());
        List<SyncResultatDto> resultats = new ArrayList<>();
        for (VenteHorsLigneDto vente : request.ventes()) {
            try {
                resultats.add(synchroniserVente(vente, appareil, receveur));
            } catch (BusinessException e) {
                resultats.add(new SyncResultatDto(referenceLisible(vente.qr()), ResultatSynchro.REJETE, List.of(), e.getMessage()));
            }
        }
        appareilRepository.save(appareil);
        return SyncReponseDto.de(resultats);
    }

    private SyncResultatDto synchroniserVente(VenteHorsLigneDto vente, Appareil appareil, Utilisateur receveur) {
        QrDecode qr = qrCodeService.decoder(vente.qr());
        if (qr.type() != TypeQr.BILLET) {
            throw new BusinessException("Ce QR n'est pas un billet.");
        }
        if (!appareil.getCode().equals(qr.signataire())) {
            throw new BusinessException("Billet signé par l'appareil " + qr.signataire() + " et non par " + appareil.getCode() + ".");
        }
        Matcher numero = NUMERO_HORS_LIGNE.matcher(qr.reference());
        if (!numero.matches() || !numero.group(1).equals(appareil.getCode())) {
            throw new BusinessException("Numéro de billet hors ligne invalide : MLT-" + appareil.getCode() + "-{compteur} attendu.");
        }
        if (!qrCodeService.signatureValide(qr, appareil.getClePublique())) {
            throw new BusinessException("Signature du billet invalide.");
        }
        if (appareil.getRevoqueLe() != null && qr.date1().isAfter(appareil.getRevoqueLe())) {
            throw new BusinessException("Vente postérieure à la révocation de l'appareil.");
        }

        // Idempotence : même numéro déjà reçu
        Optional<Billet> existant = billetRepository.findByNumeroBillet(qr.reference());
        if (existant.isPresent()) {
            if (!vente.qr().equals(existant.get().getQrCode())) {
                throw new BusinessException("Conflit : le numéro " + qr.reference()
                        + " a déjà été utilisé pour une autre vente (compteur de l'appareil réinitialisé ?).");
            }
            return new SyncResultatDto(qr.reference(), ResultatSynchro.DEJA_SYNCHRONISE, List.of(), "Déjà synchronisée.");
        }

        Affectation trajet = affectationRepository.findById(qr.id1())
                .orElseThrow(() -> new BusinessException("Trajet " + qr.id1() + " inconnu."));
        if (trajet.getLigne() == null || !Objects.equals(trajet.getLigne().getId(), qr.id2())) {
            throw new BusinessException("La ligne du billet ne correspond pas à celle du trajet.");
        }

        Passager passager = vente.passagerId() != null ? passagerRepository.findById(vente.passagerId()).orElse(null) : null;
        LocalDateTime emission = qr.date1();
        ServiceReceveur service = serviceRepository.servicesCouvrant(receveur.getId(), emission).stream().findFirst().orElse(null);

        Paiement paiement = paiementRepository.save(Paiement.builder()
                .montant((double) qr.montant())
                .date(emission)
                .modePaiement(ModePaiement.ESPECES)
                .reference("PAY-" + qr.reference())
                .statut(StatutPaiement.ENCAISSE)
                .typePaiement(TypePaiement.BILLET)
                .passager(passager)
                .encaissePar(receveur)
                .service(service)
                .build());

        Billet billet = billetRepository.save(Billet.builder()
                .numeroBillet(qr.reference())
                .dateEmission(emission)
                .statut(StatutBillet.VALIDE)
                .passager(passager)
                .affectation(trajet)
                .vendeur(receveur)
                .paiement(paiement)
                .qrCode(vente.qr())
                .horsLigne(true)
                .appareilCode(appareil.getCode())
                .synchroniseLe(LocalDateTime.now(clock))
                .build());

        long compteur = Long.parseLong(numero.group(2));
        if (compteur > appareil.getDernierCompteur()) {
            appareil.setDernierCompteur(compteur);
        }

        List<TypeAnomalie> anomalies = new ArrayList<>();
        boolean apresInterruption = trajet.getStatut() == StatutTrajet.INTERROMPU
                && trajet.getInterrompuLe() != null && emission.isAfter(trajet.getInterrompuLe());
        if (!horaireTrajetService.estDansFenetre(trajet, emission) || apresInterruption) {
            anomalies.add(signaler(TypeAnomalie.VENTE_HORS_FENETRE, "Billet " + billet.getNumeroBillet() + " émis le " + emission
                    + (apresInterruption ? " après l'interruption du trajet." : " hors de la fenêtre de montée du trajet."),
                    receveur, appareil.getCode(), trajet, billet, null));
        }
        if (service == null) {
            anomalies.add(signaler(TypeAnomalie.VENTE_SANS_SERVICE, "Billet " + billet.getNumeroBillet()
                    + " vendu sans service ouvert (ou après versement) : espèces non rattachées à un versement.",
                    receveur, appareil.getCode(), trajet, billet, null));
        }
        if (trajet.getLigne().getTarif() != null && Math.round(trajet.getLigne().getTarif()) != qr.montant()) {
            anomalies.add(signaler(TypeAnomalie.MONTANT_DIFFERENT, "Billet " + billet.getNumeroBillet() + " encaissé "
                    + qr.montant() + " FCFA au lieu de " + Math.round(trajet.getLigne().getTarif()) + " FCFA.",
                    receveur, appareil.getCode(), trajet, billet, null));
        }

        // Des transferts de ce billet ont pu être synchronisés avant lui (autre appareil) : on les rattache
        for (Validation enAttente : validationRepository.findByReferenceExterneAndBilletIsNull(billet.getNumeroBillet())) {
            enAttente.setBillet(billet);
            validationRepository.save(enAttente);
            for (Anomalie a : anomalieRepository.findByValidationIdAndTypeAndResolueFalse(enAttente.getId(), TypeAnomalie.BILLET_INCONNU)) {
                a.setResolue(true);
                a.setResolueLe(LocalDateTime.now(clock));
                a.setBillet(billet);
                anomalieRepository.save(a);
            }
            controlerTransfert(enAttente, billet);
        }

        return new SyncResultatDto(billet.getNumeroBillet(), ResultatSynchro.CREE, anomalies,
                anomalies.isEmpty() ? "Vente enregistrée." : "Vente enregistrée avec anomalies.");
    }

    // ================================================================== Validations (montées)

    @Transactional
    public SyncReponseDto synchroniserValidations(SyncValidationsRequestDto request, Utilisateur receveur) {
        Appareil appareil = trouverAppareil(request.appareilCode());
        List<SyncResultatDto> resultats = new ArrayList<>();
        for (ValidationHorsLigneDto item : request.validations()) {
            try {
                resultats.add(synchroniserValidation(item, appareil, receveur));
            } catch (BusinessException e) {
                resultats.add(new SyncResultatDto(item.idLocal(), ResultatSynchro.REJETE, List.of(), e.getMessage()));
            }
        }
        return SyncReponseDto.de(resultats);
    }

    private SyncResultatDto synchroniserValidation(ValidationHorsLigneDto item, Appareil appareil, Utilisateur receveur) {
        String idExterne = appareil.getCode() + ":" + item.idLocal();
        if (validationRepository.existsByIdExterne(idExterne)) {
            return new SyncResultatDto(item.idLocal(), ResultatSynchro.DEJA_SYNCHRONISE, List.of(), "Déjà synchronisée.");
        }

        QrDecode qr = qrCodeService.decoder(item.qr());
        String cle = QrCodeService.SIGNATAIRE_SERVEUR.equals(qr.signataire())
                ? qrCodeService.clePubliqueServeur()
                : appareilRepository.findByCode(qr.signataire()).map(Appareil::getClePublique).orElse(null);
        if (!qrCodeService.signatureValide(qr, cle)) {
            throw new BusinessException("Signature du QR scanné invalide ou signataire inconnu.");
        }

        Affectation trajet = affectationRepository.findById(item.affectationId())
                .orElseThrow(() -> new BusinessException("Trajet " + item.affectationId() + " inconnu."));

        return qr.type() == TypeQr.BILLET
                ? synchroniserTransfert(item, qr, trajet, appareil, receveur, idExterne)
                : synchroniserMonteeAbonne(item, qr, trajet, appareil, receveur, idExterne);
    }

    private SyncResultatDto synchroniserTransfert(ValidationHorsLigneDto item, QrDecode qr, Affectation trajet,
                                                  Appareil appareil, Utilisateur receveur, String idExterne) {
        if (qr.id1() == trajet.getId()) {
            // Billet scanné sur son propre trajet : simple vérification, la vente compte déjà la montée
            return new SyncResultatDto(item.idLocal(), ResultatSynchro.IGNORE, List.of(), "Billet scanné sur son propre trajet.");
        }

        Billet billet = billetRepository.findByNumeroBillet(qr.reference()).orElse(null);
        Validation validation = validationRepository.save(Validation.builder()
                .type(TypeValidation.TRANSFERT_BILLET)
                .dateValidation(item.dateValidation())
                .affectation(trajet)
                .agent(receveur)
                .billet(billet)
                .horsLigne(true)
                .appareilCode(appareil.getCode())
                .idExterne(idExterne)
                .referenceExterne(qr.reference())
                .build());

        List<TypeAnomalie> anomalies;
        if (billet == null) {
            anomalies = List.of(signaler(TypeAnomalie.BILLET_INCONNU, "Billet " + qr.reference()
                            + " accepté en transfert mais pas encore synchronisé par son appareil émetteur.",
                    receveur, appareil.getCode(), trajet, null, validation));
        } else {
            anomalies = controlerTransfert(validation, billet);
        }
        return new SyncResultatDto(item.idLocal(), ResultatSynchro.CREE, anomalies,
                anomalies.isEmpty() ? "Transfert confirmé." : "Transfert enregistré avec anomalies.");
    }

    /** Règles R4 appliquées a posteriori à un transfert accepté hors ligne. */
    private List<TypeAnomalie> controlerTransfert(Validation validation, Billet billet) {
        List<TypeAnomalie> anomalies = new ArrayList<>();
        Affectation origine = billet.getAffectation();
        Affectation destination = validation.getAffectation();
        Utilisateur agent = validation.getAgent();
        String code = validation.getAppareilCode();
        String ref = "Billet " + billet.getNumeroBillet();

        if (billet.getStatut() == StatutBillet.ANNULE) {
            anomalies.add(signaler(TypeAnomalie.BILLET_ANNULE_UTILISE, ref + " annulé mais accepté à bord.",
                    agent, code, destination, billet, validation));
        }
        boolean memeLigne = origine.getLigne() != null && destination.getLigne() != null
                && Objects.equals(origine.getLigne().getId(), destination.getLigne().getId());
        if (!memeLigne || !Objects.equals(origine.getDate(), destination.getDate())
                || !destination.getHeureDebut().isAfter(origine.getHeureDebut())) {
            anomalies.add(signaler(TypeAnomalie.TRANSFERT_HORS_REGLE, ref
                    + " transféré hors règle (autre ligne, autre jour ou trajet antérieur).", agent, code, destination, billet, validation));
        }
        if (origine.getStatut() != StatutTrajet.INTERROMPU) {
            anomalies.add(signaler(TypeAnomalie.TRANSFERT_NON_JUSTIFIE, ref
                    + " accepté en transfert alors que son trajet n'a pas été interrompu.", agent, code, destination, billet, validation));
        }
        long minutes = Duration.between(billet.getDateEmission(), validation.getDateValidation()).toMinutes();
        if (minutes > delaiTransfertMinutes) {
            anomalies.add(signaler(TypeAnomalie.DELAI_TRANSFERT_DEPASSE, ref + " présenté " + minutes
                    + " min après son émission (maximum " + delaiTransfertMinutes + " min).", agent, code, destination, billet, validation));
        }
        if (validationRepository.existsByBilletIdAndTypeAndIdNot(billet.getId(), TypeValidation.TRANSFERT_BILLET, validation.getId())) {
            anomalies.add(signaler(TypeAnomalie.TRANSFERT_MULTIPLE, ref + " transféré plusieurs fois.",
                    agent, code, destination, billet, validation));
        }
        return anomalies;
    }

    private SyncResultatDto synchroniserMonteeAbonne(ValidationHorsLigneDto item, QrDecode qr, Affectation trajet,
                                                     Appareil appareil, Utilisateur receveur, String idExterne) {
        TitreTransport titre = titreRepository.findByCodeTitre(qr.reference())
                .orElseThrow(() -> new BusinessException("Abonnement " + qr.reference() + " inconnu."));

        boolean dejaPresente = validationRepository.existsByTitreTransportIdAndAffectationId(titre.getId(), trajet.getId());
        Validation validation = validationRepository.save(Validation.builder()
                .type(TypeValidation.MONTEE_ABONNE)
                .dateValidation(item.dateValidation())
                .affectation(trajet)
                .agent(receveur)
                .titreTransport(titre)
                .horsLigne(true)
                .appareilCode(appareil.getCode())
                .idExterne(idExterne)
                .referenceExterne(qr.reference())
                .build());

        List<TypeAnomalie> anomalies = new ArrayList<>();
        LocalDateTime quand = item.dateValidation();
        String motif = null;
        if (titre.getStatut() == StatutTitreTransport.SUSPENDU) {
            motif = "suspendu";
        } else if (quand.isBefore(titre.getDateDebut()) || quand.isAfter(titre.getDateFin())) {
            motif = "hors de sa période de validité";
        } else if (quand.isAfter(qr.expire())) {
            motif = "présenté avec un QR expiré le " + qr.expire();
        }
        if (motif != null) {
            anomalies.add(signaler(TypeAnomalie.ABONNEMENT_INVALIDE, "Abonnement " + titre.getCodeTitre() + " " + motif + ".",
                    receveur, appareil.getCode(), trajet, null, validation));
        }
        if (dejaPresente) {
            anomalies.add(signaler(TypeAnomalie.ABONNEMENT_DEJA_PRESENTE, "Abonnement " + titre.getCodeTitre()
                    + " présenté plusieurs fois sur le même trajet.", receveur, appareil.getCode(), trajet, null, validation));
        }
        return new SyncResultatDto(item.idLocal(), ResultatSynchro.CREE, anomalies,
                anomalies.isEmpty() ? "Montée enregistrée." : "Montée enregistrée avec anomalies.");
    }

    // ================================================================== Utilitaires

    private Appareil trouverAppareil(String code) {
        return appareilRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Appareil " + code + " non enrôlé."));
    }

    private TypeAnomalie signaler(TypeAnomalie type, String description, Utilisateur agent, String appareilCode,
                                  Affectation trajet, Billet billet, Validation validation) {
        anomalieRepository.save(Anomalie.builder()
                .type(type)
                .description(description)
                .detecteeLe(LocalDateTime.now(clock))
                .agent(agent)
                .appareilCode(appareilCode)
                .affectation(trajet)
                .billet(billet)
                .validation(validation)
                .build());
        return type;
    }

    private static String referenceLisible(String qr) {
        if (qr == null) {
            return null;
        }
        String[] champs = qr.split("\\|");
        return champs.length > 2 ? champs[2] : qr.substring(0, Math.min(qr.length(), 30));
    }
}
