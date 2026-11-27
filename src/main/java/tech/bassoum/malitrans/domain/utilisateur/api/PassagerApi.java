package tech.bassoum.malitrans.domain.utilisateur.api;

import jakarta.validation.Valid;
import jakarta.validation.groups.Default;
import org.springframework.validation.annotation.Validated;
import tech.bassoum.malitrans.shared.validation.ValidationCreation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.shared.security.AccesService;
import tech.bassoum.malitrans.domain.utilisateur.dto.PassagerRequestDto;
import tech.bassoum.malitrans.domain.utilisateur.dto.PassagerResponseDto;
import tech.bassoum.malitrans.domain.utilisateur.service.PassagerService;

import tech.bassoum.malitrans.shared.web.PageResponseDto;
import tech.bassoum.malitrans.shared.web.Pagination;
import java.util.List;

@RestController
@RequestMapping("/api/auth/passagers")
@RequiredArgsConstructor
public class PassagerApi {

    private final PassagerService passagerService;
    private final AccesService accesService;

    @PostMapping("/inscription")
    public ResponseEntity<PassagerResponseDto> inscrire(@Validated({Default.class, ValidationCreation.class}) @RequestBody PassagerRequestDto requestDto) {
        PassagerResponseDto nouveauPassager = passagerService.inscrirePassager(requestDto);
        return new ResponseEntity<>(nouveauPassager, HttpStatus.CREATED);
    }

    // Ex : GET /api/auth/passagers?page=0&taille=20 (admin)
    @GetMapping
    public ResponseEntity<PageResponseDto<PassagerResponseDto>> listerPassagers(
            @RequestParam(defaultValue = Pagination.PAGE_DEFAUT) int page,
            @RequestParam(defaultValue = Pagination.TAILLE_DEFAUT) int taille) {
        return ResponseEntity.ok(passagerService.listerPassagers(page, taille));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PassagerResponseDto> obtenirPassagerParId(@PathVariable Long id,
                                                                    @AuthenticationPrincipal Utilisateur courant) {
        accesService.verifierPassagerOuRole(id, courant, RoleUtilisateur.ROLE_ADMIN);
        return ResponseEntity.ok(passagerService.recupererPassagerParId(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PassagerResponseDto> modifierPassager(@PathVariable Long id, @Valid @RequestBody PassagerRequestDto requestDto,
                                                                @AuthenticationPrincipal Utilisateur courant) {
        accesService.verifierPassagerOuRole(id, courant, RoleUtilisateur.ROLE_ADMIN);
        return ResponseEntity.ok(passagerService.modifierPassager(id, requestDto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimerPassager(@PathVariable Long id, @AuthenticationPrincipal Utilisateur courant) {
        accesService.verifierPassagerOuRole(id, courant, RoleUtilisateur.ROLE_ADMIN);
        passagerService.supprimerPassager(id);
        return ResponseEntity.noContent().build();
    }
}
