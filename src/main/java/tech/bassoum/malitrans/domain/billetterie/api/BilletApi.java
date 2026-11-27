package tech.bassoum.malitrans.domain.billetterie.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.billetterie.dto.AchatBilletRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.AnnulationBilletRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.BilletResponseDto;
import tech.bassoum.malitrans.domain.billetterie.dto.ControleBilletResponseDto;
import tech.bassoum.malitrans.domain.billetterie.service.BilletService;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.shared.security.AccesService;

import java.util.List;

@RestController
@RequestMapping("/api/billets")
@RequiredArgsConstructor
public class BilletApi {

    private final BilletService billetService;
    private final AccesService accesService;

    // Vente à bord par le receveur (rôle CONTROLEUR), en espèces, pendant le trajet uniquement
    @PostMapping("/acheter")
    public ResponseEntity<BilletResponseDto> vendreABord(@Valid @RequestBody AchatBilletRequestDto request,
                                                         @AuthenticationPrincipal Utilisateur vendeur) {
        return ResponseEntity.status(HttpStatus.CREATED).body(billetService.vendreABord(request, vendeur));
    }

    // Scan non consommant : affectationId = trajet (bus) sur lequel se trouve le receveur
    // Ex : POST /api/billets/controler/MLT-2026-AB12CD34?affectationId=42
    @PostMapping("/controler/{numeroBillet}")
    public ResponseEntity<ControleBilletResponseDto> controler(@PathVariable String numeroBillet,
                                                               @RequestParam Long affectationId,
                                                               @AuthenticationPrincipal Utilisateur agent) {
        return ResponseEntity.ok(billetService.controler(numeroBillet, affectationId, agent));
    }

    // Correction d'une erreur de vente (contre-écriture), réservée à la supervision
    @PostMapping("/{id}/annuler")
    public ResponseEntity<BilletResponseDto> annuler(@PathVariable Long id,
                                                     @Valid @RequestBody AnnulationBilletRequestDto request,
                                                     @AuthenticationPrincipal Utilisateur auteur) {
        return ResponseEntity.ok(billetService.annuler(id, request.motif(), auteur));
    }

    @GetMapping("/passager/{passagerId}")
    public ResponseEntity<List<BilletResponseDto>> getBilletsByPassager(@PathVariable Long passagerId,
                                                                        @AuthenticationPrincipal Utilisateur courant) {
        accesService.verifierPassagerOuRole(passagerId, courant, RoleUtilisateur.ROLE_ADMIN, RoleUtilisateur.ROLE_CAISSIER);
        return ResponseEntity.ok(billetService.getBilletsByPassager(passagerId));
    }

    // Billets vendus sur un trajet (supervision, rapprochement de caisse)
    @GetMapping("/trajet/{affectationId}")
    public ResponseEntity<List<BilletResponseDto>> getBilletsByTrajet(@PathVariable Long affectationId) {
        return ResponseEntity.ok(billetService.getBilletsByAffectation(affectationId));
    }
}
