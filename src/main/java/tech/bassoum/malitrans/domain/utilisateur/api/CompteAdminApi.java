package tech.bassoum.malitrans.domain.utilisateur.api;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.utilisateur.dto.StatutCompteResponseDto;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.domain.utilisateur.service.CompteService;

/** Suspension / réactivation des comptes (passagers et employés), réservée à l'admin. */
@RestController
@RequestMapping("/api/admin/utilisateurs")
@RequiredArgsConstructor
public class CompteAdminApi {

    private final CompteService compteService;

    @PostMapping("/{id}/suspendre")
    public ResponseEntity<StatutCompteResponseDto> suspendre(@PathVariable Long id, @AuthenticationPrincipal Utilisateur admin) {
        return ResponseEntity.ok(compteService.suspendre(id, admin));
    }

    @PostMapping("/{id}/reactiver")
    public ResponseEntity<StatutCompteResponseDto> reactiver(@PathVariable Long id) {
        return ResponseEntity.ok(compteService.reactiver(id));
    }
}
