package tech.bassoum.malitrans.domain.billetterie.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.dto.AchatBilletRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.BilletResponseDto;
import tech.bassoum.malitrans.domain.billetterie.dto.ControleBilletResponseDto;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;
import tech.bassoum.malitrans.domain.billetterie.model.Validation;
import tech.bassoum.malitrans.domain.billetterie.repository.BilletRepository;
import tech.bassoum.malitrans.domain.billetterie.repository.ValidationRepository;
import tech.bassoum.malitrans.domain.exploitation.enums.StatutTrajet;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.repository.AffectationRepository;
import tech.bassoum.malitrans.domain.exploitation.service.HoraireTrajetService;
import tech.bassoum.malitrans.domain.paiement.enums.ModePaiement;
import tech.bassoum.malitrans.domain.paiement.enums.StatutPaiement;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.paiement.enums.TypePaiement;
import tech.bassoum.malitrans.domain.paiement.model.ServiceReceveur;
import tech.bassoum.malitrans.domain.paiement.service.ServiceReceveurService;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.domain.utilisateur.repository.PassagerRepository;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Billetterie « vente à bord » : le billet est acheté à la montée auprès du receveur (R1, R2),
 * payé en espèces (R6), jamais supprimé (R7), transférable une fois après une panne (R4).
 */
@Service
@RequiredArgsConstructor
public class BilletService {

    private final Clock clock;
    private final BilletRepository billetRepository;
    private final ValidationRepository validationRepository;
    private final PassagerRepository passagerRepository;
    private final AffectationRepository affectationRepository;
    private final PaiementRepository paiementRepository;
    private final HoraireTrajetService horaireTrajetService;
    private final ServiceReceveurService serviceReceveurService;
    private final QrCodeService qrCodeService;

    @Transactional
    public BilletResponseDto vendreABord(AchatBilletRequestDto request, Utilisateur vendeur) {
        Passager passager = null;
        if (request.passagerId() != null) {
            passager = passagerRepository.findById(request.passagerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Passager introuvable avec l'ID : " + request.passagerId()));
        }

        Affectation trajet = trouverTrajet(request.affectationId());
        if (trajet.getLigne() == null || trajet.getLigne().getTarif() == null) {
            throw new BusinessException("Aucune ligne ou aucun tarif n'est défini pour ce trajet.");
        }

        // R2 : vente uniquement pendant la fenêtre de montée. R5 : aucun blocage sur la capacité.
        horaireTrajetService.verifierMonteeOuverte(trajet);

        // R8 : toute vente est rattachée au service ouvert du receveur (traçabilité des espèces)
        ServiceReceveur service = serviceReceveurService.exigerServiceOuvert(vendeur);

        LocalDateTime maintenant = LocalDateTime.now(clock);
        Paiement paiement = paiementRepository.save(Paiement.builder()
                .montant(trajet.getLigne().getTarif())
                .date(maintenant)
                .modePaiement(ModePaiement.ESPECES)
                .reference("PAY-" + codeAleatoire())
                .statut(StatutPaiement.ENCAISSE)
                .typePaiement(TypePaiement.BILLET)
                .passager(passager)
                .encaissePar(vendeur)
                .service(service)
                .build());

        Billet billet = Billet.builder()
                .numeroBillet("MLT-" + Year.now().getValue() + "-" + codeAleatoire())
                .dateEmission(maintenant)
                .statut(StatutBillet.VALIDE)
                .passager(passager)
                .affectation(trajet)
                .vendeur(vendeur)
                .paiement(paiement)
                .build();
        billet.setQrCode(qrCodeService.qrBilletServeur(billet));

        return mapToResponse(billetRepository.save(billet));
    }

    /**
     * Scan d'un billet à bord (non consommant). Le billet est accepté :
     * - sur son propre trajet ;
     * - une seule fois sur un trajet suivant de la même ligne, le même jour, si son trajet a été interrompu (R4).
     */
    @Transactional
    public ControleBilletResponseDto controler(String numeroBillet, Long affectationIdControle, Utilisateur agent) {
        Affectation trajetControle = trouverTrajet(affectationIdControle);

        Billet billet = billetRepository.findByNumeroBillet(numeroBillet)
                .orElseThrow(() -> new ResourceNotFoundException("Billet invalide ou introuvable : " + numeroBillet));

        if (billet.getStatut() == StatutBillet.ANNULE) {
            throw new BusinessException("Ce billet a été annulé et n'est plus valable.");
        }

        Affectation trajetOrigine = billet.getAffectation();
        if (trajetOrigine.getId().equals(trajetControle.getId())) {
            return new ControleBilletResponseDto(false, "Billet valable sur ce trajet.", mapToResponse(billet));
        }

        verifierTransfertPossible(billet, trajetOrigine, trajetControle);

        validationRepository.save(Validation.builder()
                .type(TypeValidation.TRANSFERT_BILLET)
                .dateValidation(LocalDateTime.now(clock))
                .affectation(trajetControle)
                .agent(agent)
                .billet(billet)
                .build());

        return new ControleBilletResponseDto(true,
                "Billet accepté en transfert (trajet de " + trajetOrigine.getHeureDebut() + " interrompu).",
                mapToResponse(billet));
    }

    /**
     * Correction d'une erreur de vente par contre-écriture (R7) : le billet reste en base, marqué ANNULE.
     */
    @Transactional
    public BilletResponseDto annuler(Long billetId, String motif, Utilisateur auteur) {
        Billet billet = billetRepository.findById(billetId)
                .orElseThrow(() -> new ResourceNotFoundException("Billet introuvable avec l'ID : " + billetId));

        if (billet.getStatut() == StatutBillet.ANNULE) {
            throw new BusinessException("Ce billet est déjà annulé.");
        }

        // Une fois les espèces du service versées et comptées, la caisse est figée
        Paiement paiement = billet.getPaiement();
        if (paiement != null && paiement.getService() != null
                && paiement.getService().getStatut() == StatutService.VERSE) {
            throw new BusinessException("Impossible d'annuler : les espèces de ce service ont déjà été versées.");
        }

        billet.setStatut(StatutBillet.ANNULE);
        billet.setMotifAnnulation(motif.trim());
        billet.setDateAnnulation(LocalDateTime.now(clock));
        billet.setAnnulePar(auteur);
        return mapToResponse(billetRepository.save(billet));
    }

    @Transactional(readOnly = true)
    public List<BilletResponseDto> getBilletsByPassager(Long passagerId) {
        return billetRepository.findByPassagerIdOrderByDateEmissionDesc(passagerId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BilletResponseDto> getBilletsByAffectation(Long affectationId) {
        return billetRepository.findByAffectationId(affectationId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    private void verifierTransfertPossible(Billet billet, Affectation origine, Affectation destination) {
        String refusBase = "Billet non valable sur ce trajet : il a été émis pour la ligne "
                + (origine.getLigne() != null ? origine.getLigne().getNumero() : "?")
                + " le " + origine.getDate() + " à " + origine.getHeureDebut();

        if (origine.getStatut() != StatutTrajet.INTERROMPU) {
            throw new BusinessException(refusBase + ".");
        }

        boolean memeLigne = origine.getLigne() != null && destination.getLigne() != null
                && Objects.equals(origine.getLigne().getId(), destination.getLigne().getId());
        boolean memeJour = Objects.equals(origine.getDate(), destination.getDate());
        boolean trajetSuivant = destination.getHeureDebut().isAfter(origine.getHeureDebut());

        if (!memeLigne || !memeJour || !trajetSuivant) {
            throw new BusinessException(refusBase
                    + " (interrompu) : transfert possible uniquement sur un trajet suivant de la même ligne, le même jour.");
        }

        if (validationRepository.existsByBilletIdAndType(billet.getId(), TypeValidation.TRANSFERT_BILLET)) {
            throw new BusinessException("Ce billet a déjà été utilisé pour un transfert.");
        }

        horaireTrajetService.verifierMonteeOuverte(destination);
    }

    private Affectation trouverTrajet(Long affectationId) {
        return affectationRepository.findById(affectationId)
                .orElseThrow(() -> new ResourceNotFoundException("Trajet introuvable avec l'ID : " + affectationId));
    }

    private static String codeAleatoire() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private BilletResponseDto mapToResponse(Billet b) {
        String nomComplet = b.getPassager() != null
                ? b.getPassager().getPrenom() + " " + b.getPassager().getNom()
                : "Passager ponctuel";
        Affectation a = b.getAffectation();

        return new BilletResponseDto(
                b.getId(),
                b.getNumeroBillet(),
                b.getDateEmission(),
                b.getStatut(),
                b.getPaiement() != null ? b.getPaiement().getMontant() : 0.0,
                b.getPaiement() != null ? b.getPaiement().getModePaiement().name() : null,
                b.getPaiement() != null ? b.getPaiement().getReference() : null,
                b.getPassager() != null ? b.getPassager().getId() : null,
                nomComplet,
                a.getId(),
                a.getLigne() != null ? a.getLigne().getNumero() : null,
                a.getLigne() != null ? a.getLigne().getNom() : null,
                a.getDate(),
                a.getHeureDebut(),
                a.getVehicule() != null ? a.getVehicule().getImmatriculation() : null,
                b.getVendeur() != null ? b.getVendeur().getId() : null,
                b.getMotifAnnulation(),
                b.getDateAnnulation(),
                b.getQrCode(),
                Boolean.TRUE.equals(b.getHorsLigne())
        );
    }
}
