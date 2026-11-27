package tech.bassoum.malitrans.domain.billetterie.service;

import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;
import tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation;
import tech.bassoum.malitrans.domain.billetterie.model.Validation;
import tech.bassoum.malitrans.domain.billetterie.repository.ValidationRepository;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.repository.AffectationRepository;
import tech.bassoum.malitrans.domain.exploitation.service.HoraireTrajetService;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.dto.SouscriptionTitreRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.QrAbonnementResponseDto;
import tech.bassoum.malitrans.domain.billetterie.dto.TitreTransportResponseDto;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutTitreTransport;
import tech.bassoum.malitrans.domain.billetterie.model.ConfigurationAbonnement;
import tech.bassoum.malitrans.domain.billetterie.model.TitreTransport;
import tech.bassoum.malitrans.domain.billetterie.repository.TitreTransportRepository;
import tech.bassoum.malitrans.domain.paiement.enums.ModePaiement;
import tech.bassoum.malitrans.domain.paiement.enums.StatutPaiement;
import tech.bassoum.malitrans.domain.paiement.enums.TypePaiement;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.domain.utilisateur.repository.PassagerRepository;

import org.springframework.data.domain.Sort;
import tech.bassoum.malitrans.shared.web.PageResponseDto;
import tech.bassoum.malitrans.shared.web.Pagination;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TitreTransportService {

    private final Clock clock;
    private final TitreTransportRepository titreRepository;
    private final PassagerRepository passagerRepository;
    private final PaiementRepository paiementRepository;
    private final ConfigurationAbonnementService configurationService;
    private final AffectationRepository affectationRepository;
    private final ValidationRepository validationRepository;
    private final HoraireTrajetService horaireTrajetService;
    private final QrCodeService qrCodeService;

    @Transactional
    public TitreTransportResponseDto souscrireOuRenouveler(SouscriptionTitreRequestDto request, Utilisateur caissier) {
        Passager passager = passagerRepository.findById(request.passagerId())
                .orElseThrow(() -> new ResourceNotFoundException("Passager introuvable avec l'ID : " + request.passagerId()));

        ConfigurationAbonnement config = configurationService.getConfigurationActive();
        LocalDateTime maintenant = LocalDateTime.now(clock);

        // Si le passager a déjà un titre ACTIF non expiré, on prolonge à partir de sa dateFin
        LocalDateTime dateDebut = titreRepository
                .findFirstByPassagerIdAndStatutAndDateFinAfterOrderByDateFinDesc(
                        passager.getId(),
                        StatutTitreTransport.ACTIF,
                        maintenant
                )
                .map(TitreTransport::getDateFin)
                .orElse(maintenant);

        LocalDateTime dateFin = dateDebut.plusDays(config.getDureeJours());

        String refPaiement = "PAY-PASS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Paiement paiement = Paiement.builder()
                .montant(config.getPrix())
                .date(maintenant)
                .modePaiement(ModePaiement.ESPECES)
                .reference(refPaiement)
                .statut(StatutPaiement.ENCAISSE)
                .typePaiement(TypePaiement.TITRE_TRANSPORT)
                .passager(passager)
                .encaissePar(caissier)
                .build();

        paiement = paiementRepository.save(paiement);

        TitreTransport titre = TitreTransport.builder()
                .codeTitre(genererCodeTitre())
                .dateDebut(dateDebut)
                .dateFin(dateFin)
                .montantPaye(config.getPrix())
                .statut(StatutTitreTransport.ACTIF)
                .passager(passager)
                .paiement(paiement)
                .build();

        return mapToResponse(titreRepository.save(titre));
    }

    /**
     * Scan d'un abonnement à la montée : vérifie sa validité (sans le consommer) et enregistre la montée
     * sur le trajet du receveur. Un même abonnement ne peut monter qu'une fois par trajet (anti-partage).
     */
    @Transactional(noRollbackFor = BusinessException.class) // conserve le passage à EXPIRE malgré le refus
    public TitreTransportResponseDto verifierTitre(String codeTitre, Long affectationIdControle, Utilisateur agent) {
        Affectation trajet = affectationRepository.findById(affectationIdControle)
                .orElseThrow(() -> new ResourceNotFoundException("Trajet introuvable avec l'ID : " + affectationIdControle));

        TitreTransport titre = titreRepository.findByCodeTitre(codeTitre)
                .orElseThrow(() -> new ResourceNotFoundException("Titre de transport introuvable : " + codeTitre));

        LocalDateTime maintenant = LocalDateTime.now(clock);

        if (titre.getStatut() == StatutTitreTransport.SUSPENDU) {
            throw new BusinessException("Titre de transport suspendu.");
        }

        if (maintenant.isAfter(titre.getDateFin())) {
            titre.setStatut(StatutTitreTransport.EXPIRE);
            titreRepository.save(titre);
            throw new BusinessException("Titre de transport expiré le " + titre.getDateFin());
        }

        if (maintenant.isBefore(titre.getDateDebut())) {
            throw new BusinessException("Cet abonnement n'est valable qu'à partir du " + titre.getDateDebut() + ".");
        }

        horaireTrajetService.verifierMonteeOuverte(trajet);

        if (validationRepository.existsByTitreTransportIdAndAffectationId(titre.getId(), trajet.getId())) {
            throw new BusinessException("Cet abonnement a déjà été présenté sur ce trajet.");
        }

        validationRepository.save(Validation.builder()
                .type(TypeValidation.MONTEE_ABONNE)
                .dateValidation(maintenant)
                .affectation(trajet)
                .agent(agent)
                .titreTransport(titre)
                .build());

        return mapToResponse(titre);
    }

    /** Suspension (fraude, perte de carte…) : le titre est refusé au scan et listé dans les données embarquées. */
    @Transactional
    public TitreTransportResponseDto suspendre(String codeTitre) {
        TitreTransport titre = trouverParCode(codeTitre);
        if (titre.getStatut() != StatutTitreTransport.ACTIF) {
            throw new BusinessException("Seul un abonnement actif peut être suspendu (statut actuel : " + titre.getStatut() + ").");
        }
        titre.setStatut(StatutTitreTransport.SUSPENDU);
        return mapToResponse(titreRepository.save(titre));
    }

    /** Réactivation : impossible si le titre a expiré entre-temps. */
    @Transactional(noRollbackFor = BusinessException.class)
    public TitreTransportResponseDto reactiver(String codeTitre) {
        TitreTransport titre = trouverParCode(codeTitre);
        if (titre.getStatut() != StatutTitreTransport.SUSPENDU) {
            throw new BusinessException("Seul un abonnement suspendu peut être réactivé.");
        }
        if (LocalDateTime.now(clock).isAfter(titre.getDateFin())) {
            titre.setStatut(StatutTitreTransport.EXPIRE);
            titreRepository.save(titre);
            throw new BusinessException("Abonnement expiré le " + titre.getDateFin() + " : réactivation impossible.");
        }
        titre.setStatut(StatutTitreTransport.ACTIF);
        return mapToResponse(titreRepository.save(titre));
    }

    private TitreTransport trouverParCode(String codeTitre) {
        return titreRepository.findByCodeTitre(codeTitre)
                .orElseThrow(() -> new ResourceNotFoundException("Titre de transport introuvable : " + codeTitre));
    }

    /** QR signé de l'abonnement, à validité courte. */
    @Transactional(readOnly = true)
    public QrAbonnementResponseDto genererQr(String codeTitre) {
        TitreTransport titre = titreRepository.findByCodeTitre(codeTitre)
                .orElseThrow(() -> new ResourceNotFoundException("Titre de transport introuvable : " + codeTitre));
        if (titre.getStatut() == StatutTitreTransport.SUSPENDU) {
            throw new BusinessException("Titre de transport suspendu.");
        }
        if (LocalDateTime.now(clock).isAfter(titre.getDateFin())) {
            throw new BusinessException("Titre de transport expiré le " + titre.getDateFin());
        }
        String qr = qrCodeService.qrAbonnement(titre);
        return new QrAbonnementResponseDto(titre.getCodeTitre(), titre.getPassager().getId(), qr,
                qrCodeService.decoder(qr).expire());
    }

    @Transactional(readOnly = true)
    public List<TitreTransportResponseDto> getTitresByPassager(Long passagerId) {
        return titreRepository.findByPassagerIdOrderByDateDebutDesc(passagerId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponseDto<TitreTransportResponseDto> getAllTitres(int page, int taille) {
        return PageResponseDto.de(titreRepository.findAll(
                Pagination.de(page, taille, Sort.by(Sort.Order.desc("dateDebut")))), this::mapToResponse);
    }

    private String genererCodeTitre() {
        String randomCode = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return "PASS-" + Year.now().getValue() + "-" + randomCode;
    }

    private TitreTransportResponseDto mapToResponse(TitreTransport t) {
        LocalDateTime maintenant = LocalDateTime.now(clock);
        boolean estValide = t.getStatut() == StatutTitreTransport.ACTIF
                && !maintenant.isBefore(t.getDateDebut())
                && !maintenant.isAfter(t.getDateFin());

        String nomComplet = t.getPassager() != null
                ? t.getPassager().getPrenom() + " " + t.getPassager().getNom()
                : null;

        return new TitreTransportResponseDto(
                t.getId(),
                t.getCodeTitre(),
                t.getDateDebut(),
                t.getDateFin(),
                t.getMontantPaye(),
                t.getStatut(),
                estValide,
                t.getPassager() != null ? t.getPassager().getId() : null,
                nomComplet,
                t.getPaiement() != null ? t.getPaiement().getModePaiement().name() : null,
                t.getPaiement() != null ? t.getPaiement().getReference() : null
        );
    }
}
