package tech.bassoum.malitrans.domain.billetterie.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.shared.security.AccesService;
import tech.bassoum.malitrans.domain.billetterie.dto.AchatBilletRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.BilletResponseDto;
import tech.bassoum.malitrans.domain.billetterie.service.BilletService;

import java.util.List;

@RestController
@RequestMapping("/api/billets")
@RequiredArgsConstructor
public class BilletApi {

    private final BilletService billetService;
    private final AccesService accesService;

    @PostMapping("/acheter")
    public ResponseEntity<BilletResponseDto> acheterBillet(@Valid @RequestBody AchatBilletRequestDto request,
                                                           @AuthenticationPrincipal Utilisateur courant) {
        Long passagerId = accesService.resoudrePassagerAcheteur(request.passagerId(), courant);
        AchatBilletRequestDto achat = new AchatBilletRequestDto(
                passagerId, request.affectationId(), request.modePaiement(), request.referencePaiement());
        return ResponseEntity.status(HttpStatus.CREATED).body(billetService.acheterBillet(achat));
    }

    @GetMapping("/passager/{passagerId}")
    public ResponseEntity<List<BilletResponseDto>> getBilletsByPassager(@PathVariable Long passagerId,
                                                                        @AuthenticationPrincipal Utilisateur courant) {
        accesService.verifierPassagerOuRole(passagerId, courant, RoleUtilisateur.ROLE_ADMIN, RoleUtilisateur.ROLE_CAISSIER);
        return ResponseEntity.ok(billetService.getBilletsByPassager(passagerId));
    }

    // Scan du QR Code par le contrôleur à bord : affectationId = trajet (bus) sur lequel il se trouve
    // Ex : POST /api/billets/controler/MLT-2026-AB12CD34?affectationId=42
    @PostMapping("/controler/{numeroBillet}")
    public ResponseEntity<BilletResponseDto> controlerBillet(@PathVariable String numeroBillet,
                                                             @RequestParam Long affectationId) {
        return ResponseEntity.ok(billetService.validerEmbarquement(numeroBillet, affectationId));
    }
}
