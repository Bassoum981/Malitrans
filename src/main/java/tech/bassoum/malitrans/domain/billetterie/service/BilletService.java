package tech.bassoum.malitrans.domain.billetterie.service;

import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.dto.AchatBilletRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.BilletResponseDto;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;
import tech.bassoum.malitrans.domain.billetterie.repository.BilletRepository;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.exploitation.repository.AffectationRepository;
import tech.bassoum.malitrans.domain.paiement.enums.TypePaiement;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.domain.utilisateur.repository.PassagerRepository;
import tech.bassoum.malitrans.domain.vehicule.model.Vehicule;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BilletService {

    private final BilletRepository billetRepository;
    private final PassagerRepository passagerRepository;
    private final AffectationRepository affectationRepository;
    private final PaiementRepository paiementRepository;

    @Transactional
    public BilletResponseDto acheterBillet(AchatBilletRequestDto request) {
        // 1. Passager optionnel pour un billet ponctuel
        Passager passager = null;
        if (request.passagerId() != null) {
            passager = passagerRepository.findById(request.passagerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Passager introuvable avec l'ID : " + request.passagerId()));
        }

        // 2. Affectation et tarif de la ligne (verrouillée jusqu'à la fin de la transaction)
        Affectation affectation = affectationRepository.findByIdForUpdate(request.affectationId())
                .orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable avec l'ID : " + request.affectationId()));

        if (affectation.getLigne() == null || affectation.getLigne().getTarif() == null) {
            throw new BusinessException("Aucune ligne ou aucun tarif n'est défini pour cette affectation.");
        }

        // 3. Vente impossible sur un trajet terminé (reste possible pendant le trajet : vente à bord)
        verifierTrajetNonTermine(affectation);

        // 4. Contrôle de capacité du bus (placement libre, assis + debout)
        verifierCapaciteDisponible(affectation);

        // 5. Paiement de type BILLET (sans passager si achat ponctuel anonyme)
        String refPaiement = (request.referencePaiement() != null && !request.referencePaiement().isBlank())
                ? request.referencePaiement()
                : "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Paiement paiement = Paiement.builder()
                .montant(affectation.getLigne().getTarif())
                .date(LocalDateTime.now())
                .modePaiement(request.modePaiement())
                .reference(refPaiement)
                .statut("Réussi")
                .typePaiement(TypePaiement.BILLET)
                .passager(passager)
                .build();

        paiement = paiementRepository.save(paiement);

        // 6. Émission du billet ponctuel
        Billet billet = Billet.builder()
                .numeroBillet(genererNumeroBillet())
                .dateEmission(LocalDateTime.now())
                .statut(StatutBillet.VALIDE)
                .passager(passager)
                .affectation(affectation)
                .paiement(paiement)
                .build();

        return mapToResponse(billetRepository.save(billet));
    }

    @Transactional
    public BilletResponseDto validerEmbarquement(String numeroBillet, Long affectationIdControle) {
        if (!affectationRepository.existsById(affectationIdControle)) {
            throw new ResourceNotFoundException("Trajet du contrôleur introuvable avec l'ID : " + affectationIdControle);
        }

        Billet billet = billetRepository.findByNumeroBillet(numeroBillet)
                .orElseThrow(() -> new ResourceNotFoundException("Billet invalide ou introuvable : " + numeroBillet));

        if (billet.getStatut() == StatutBillet.UTILISE) {
            throw new BusinessException("Alerte : Ce billet a déjà été utilisé !");
        }

        if (billet.getStatut() == StatutBillet.ANNULE) {
            throw new BusinessException("Ce billet a été annulé et n'est plus valable.");
        }

        if (billet.getStatut() != StatutBillet.VALIDE) {
            throw new BusinessException("Ce billet n'est pas encore payé/validé.");
        }

        // Un billet n'est valable que pour le trajet sur lequel il a été vendu
        Affectation trajetDuBillet = billet.getAffectation();
        if (!trajetDuBillet.getId().equals(affectationIdControle)) {
            String ligne = trajetDuBillet.getLigne() != null ? trajetDuBillet.getLigne().getNumero() : "?";
            throw new BusinessException("Billet non valable sur ce trajet : il a été émis pour la ligne " + ligne
                    + " le " + trajetDuBillet.getDate() + " à " + trajetDuBillet.getHeureDebut() + ".");
        }

        billet.setStatut(StatutBillet.UTILISE);
        return mapToResponse(billetRepository.save(billet));
    }

    @Transactional
    public BilletResponseDto annulerBillet(Long billetId) {
        Billet billet = billetRepository.findById(billetId)
                .orElseThrow(() -> new ResourceNotFoundException("Billet introuvable."));

        if (billet.getStatut() == StatutBillet.UTILISE) {
            throw new BusinessException("Impossible d'annuler un billet déjà utilisé.");
        }

        billet.setStatut(StatutBillet.ANNULE);
        return mapToResponse(billetRepository.save(billet));
    }

    @Transactional(readOnly = true)
    public List<BilletResponseDto> getAllBillets() {
        return billetRepository.findAll().stream()
                .map(this::mapToResponse)
                .toList();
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

    private void verifierTrajetNonTermine(Affectation affectation) {
        if (affectation.getDate() == null || affectation.getHeureFin() == null) {
            return; // Anciennes affectations sans horaire complet : pas de contrôle possible
        }
        LocalDateTime finTrajet = LocalDateTime.of(affectation.getDate(), affectation.getHeureFin());
        if (finTrajet.isBefore(LocalDateTime.now())) {
            throw new BusinessException("Ce trajet est terminé depuis le " + affectation.getDate()
                    + " à " + affectation.getHeureFin() + " : vente impossible.");
        }
    }

    private void verifierCapaciteDisponible(Affectation affectation) {
        Vehicule vehicule = affectation.getVehicule();
        int capaciteTotale = valeurOuZero(vehicule.getCapaciteAssise()) + valeurOuZero(vehicule.getCapaciteDebout());

        // Capacité non renseignée sur le véhicule : vente impossible tant qu'elle n'est pas configurée
        if (capaciteTotale <= 0) {
            throw new BusinessException("La capacité du bus " + vehicule.getImmatriculation()
                    + " n'est pas renseignée : vente impossible pour ce trajet.");
        }

        long placesOccupees = billetRepository.countByAffectationIdAndStatutIn(
                affectation.getId(), StatutBillet.OCCUPANT_UNE_PLACE);

        if (placesOccupees >= capaciteTotale) {
            throw new BusinessException("Ce bus est complet pour ce trajet ("
                    + placesOccupees + "/" + capaciteTotale + " places).");
        }
    }

    private static int valeurOuZero(Integer valeur) {
        return valeur != null ? valeur : 0;
    }

    private String genererNumeroBillet() {
        String randomCode = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return "MLT-" + Year.now().getValue() + "-" + randomCode;
    }

    private BilletResponseDto mapToResponse(Billet b) {
        String nomComplet = b.getPassager() != null
                ? b.getPassager().getPrenom() + " " + b.getPassager().getNom()
                : "Passager ponctuel";

        return new BilletResponseDto(
                b.getId(),
                b.getNumeroBillet(),
                b.getDateEmission(),
                b.getStatut(),
                b.getPaiement() != null ? b.getPaiement().getMontant() : 0.0,
                b.getPaiement() != null ? b.getPaiement().getModePaiement() : null,
                b.getPaiement() != null ? b.getPaiement().getReference() : null,
                b.getPassager() != null ? b.getPassager().getId() : null,
                nomComplet,
                b.getAffectation().getId(),
                b.getAffectation().getLigne() != null ? b.getAffectation().getLigne().getNumero() : null,
                b.getAffectation().getLigne() != null ? b.getAffectation().getLigne().getNom() : null,
                b.getAffectation().getDate(),
                b.getAffectation().getHeureDebut(),
                b.getAffectation().getVehicule() != null ? b.getAffectation().getVehicule().getImmatriculation() : null
        );
    }
}