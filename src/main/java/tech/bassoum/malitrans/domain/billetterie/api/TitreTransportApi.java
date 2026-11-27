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
import tech.bassoum.malitrans.domain.billetterie.dto.SouscriptionTitreRequestDto;
import tech.bassoum.malitrans.domain.billetterie.dto.QrAbonnementResponseDto;
import tech.bassoum.malitrans.domain.billetterie.dto.TitreTransportResponseDto;
import tech.bassoum.malitrans.domain.billetterie.service.TitreTransportService;

import tech.bassoum.malitrans.shared.web.PageResponseDto;
import tech.bassoum.malitrans.shared.web.Pagination;
import java.util.List;

@RestController
@RequestMapping("/api/titres-transport")
@RequiredArgsConstructor
public class TitreTransportApi {

    private final TitreTransportService titreTransportService;
    private final AccesService accesService;

    // Vente ou renouvellement en agence par le caissier (espèces)
    @PostMapping("/souscrire")
    public ResponseEntity<TitreTransportResponseDto> souscrire(@Valid @RequestBody SouscriptionTitreRequestDto request,
                                                               @AuthenticationPrincipal Utilisateur caissier) {
        return ResponseEntity.status(HttpStatus.CREATED).body(titreTransportService.souscrireOuRenouveler(request, caissier));
    }

    @GetMapping("/passager/{passagerId}")
    public ResponseEntity<List<TitreTransportResponseDto>> getByPassager(@PathVariable Long passagerId,
                                                                       @AuthenticationPrincipal Utilisateur courant) {
        accesService.verifierPassagerOuRole(passagerId, courant, RoleUtilisateur.ROLE_ADMIN, RoleUtilisateur.ROLE_CAISSIER);
        return ResponseEntity.ok(titreTransportService.getTitresByPassager(passagerId));
    }

    @PostMapping("/{codeTitre}/suspendre")
    public ResponseEntity<TitreTransportResponseDto> suspendre(@PathVariable String codeTitre) {
        return ResponseEntity.ok(titreTransportService.suspendre(codeTitre));
    }

    @PostMapping("/{codeTitre}/reactiver")
    public ResponseEntity<TitreTransportResponseDto> reactiver(@PathVariable String codeTitre) {
        return ResponseEntity.ok(titreTransportService.reactiver(codeTitre));
    }

    // QR signé de l'abonnement (passager titulaire, caissier ou admin)
    @GetMapping("/{codeTitre}/qr")
    public ResponseEntity<QrAbonnementResponseDto> qr(@PathVariable String codeTitre,
                                                      @AuthenticationPrincipal Utilisateur courant) {
        QrAbonnementResponseDto qr = titreTransportService.genererQr(codeTitre);
        accesService.verifierPassagerOuRole(qr.passagerId(), courant, RoleUtilisateur.ROLE_ADMIN, RoleUtilisateur.ROLE_CAISSIER);
        return ResponseEntity.ok(qr);
    }

    // Ex : GET /api/titres-transport?page=0&taille=20 (admin)
    @GetMapping
    public ResponseEntity<PageResponseDto<TitreTransportResponseDto>> getAll(
            @RequestParam(defaultValue = Pagination.PAGE_DEFAUT) int page,
            @RequestParam(defaultValue = Pagination.TAILLE_DEFAUT) int taille) {
        return ResponseEntity.ok(titreTransportService.getAllTitres(page, taille));
    }

    // Scan de l'abonnement à la montée : enregistre la montée sur le trajet du receveur
    // Ex : POST /api/titres-transport/controler/PASS-2026-AB12CD34?affectationId=42
    @PostMapping("/controler/{codeTitre}")
    public ResponseEntity<TitreTransportResponseDto> controlerTitre(@PathVariable String codeTitre,
                                                                    @RequestParam Long affectationId,
                                                                    @AuthenticationPrincipal Utilisateur agent) {
        return ResponseEntity.ok(titreTransportService.verifierTitre(codeTitre, affectationId, agent));
    }
}
