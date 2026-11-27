package tech.bassoum.malitrans.domain.terrain.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.terrain.dto.AppareilResponseDto;
import tech.bassoum.malitrans.domain.terrain.dto.EnrolementAppareilRequestDto;
import tech.bassoum.malitrans.domain.terrain.service.AppareilService;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.util.List;

/** Enrôlement et révocation des terminaux POS (admin). */
@RestController
@RequestMapping("/api/admin/appareils")
@RequiredArgsConstructor
public class AppareilAdminApi {

    private final AppareilService appareilService;

    @PostMapping
    public ResponseEntity<AppareilResponseDto> enroler(@Valid @RequestBody EnrolementAppareilRequestDto request,
                                                       @AuthenticationPrincipal Utilisateur admin) {
        return ResponseEntity.status(HttpStatus.CREATED).body(appareilService.enroler(request, admin));
    }

    @GetMapping
    public ResponseEntity<List<AppareilResponseDto>> lister() {
        return ResponseEntity.ok(appareilService.lister());
    }

    @PostMapping("/{id}/revoquer")
    public ResponseEntity<AppareilResponseDto> revoquer(@PathVariable Long id) {
        return ResponseEntity.ok(appareilService.revoquer(id));
    }
}
