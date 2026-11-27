package tech.bassoum.malitrans.domain.paiement.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.paiement.dto.ServiceReceveurResponseDto;
import tech.bassoum.malitrans.domain.paiement.dto.VersementRequestDto;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.paiement.service.ServiceReceveurService;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.util.List;

/**
 * Services des receveurs et versements des espèces (règle R8).
 */
@RestController
@RequestMapping("/api/services-receveur")
@RequiredArgsConstructor
public class ServiceReceveurApi {

    private final ServiceReceveurService serviceReceveurService;

    // Début de service du receveur (obligatoire avant toute vente)
    @PostMapping("/ouvrir")
    public ResponseEntity<ServiceReceveurResponseDto> ouvrir(@AuthenticationPrincipal Utilisateur receveur) {
        return ResponseEntity.status(HttpStatus.CREATED).body(serviceReceveurService.ouvrir(receveur));
    }

    // Service ouvert du receveur connecté, avec le total encaissé en temps réel
    @GetMapping("/en-cours")
    public ResponseEntity<ServiceReceveurResponseDto> enCours(@AuthenticationPrincipal Utilisateur receveur) {
        return ResponseEntity.ok(serviceReceveurService.enCours(receveur));
    }

    @PostMapping("/{id}/cloturer")
    public ResponseEntity<ServiceReceveurResponseDto> cloturer(@PathVariable Long id,
                                                               @AuthenticationPrincipal Utilisateur auteur) {
        return ResponseEntity.ok(serviceReceveurService.cloturer(id, auteur));
    }

    // Le caissier compte les espèces remises : écart calculé et justifié
    @PostMapping("/{id}/versement")
    public ResponseEntity<ServiceReceveurResponseDto> verser(@PathVariable Long id,
                                                             @Valid @RequestBody VersementRequestDto request,
                                                             @AuthenticationPrincipal Utilisateur caissier) {
        return ResponseEntity.ok(serviceReceveurService.enregistrerVersement(id, request, caissier));
    }

    // Ex : GET /api/services-receveur?statut=CLOTURE (services en attente de versement)
    @GetMapping
    public ResponseEntity<List<ServiceReceveurResponseDto>> lister(@RequestParam(defaultValue = "CLOTURE") StatutService statut) {
        return ResponseEntity.ok(serviceReceveurService.lister(statut));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ServiceReceveurResponseDto> consulter(@PathVariable Long id,
                                                                @AuthenticationPrincipal Utilisateur auteur) {
        return ResponseEntity.ok(serviceReceveurService.consulter(id, auteur));
    }
}
