package tech.bassoum.malitrans.domain.paiement.model;

import jakarta.persistence.*;
import lombok.*;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

/**
 * Service d'un receveur : période pendant laquelle il vend à bord et détient des espèces.
 * Se termine par un versement au caissier (règle R8).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "services_receveur", indexes = {
        @Index(name = "idx_service_receveur_statut", columnList = "receveur_id, statut")
})
public class ServiceReceveur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receveur_id", nullable = false)
    private Utilisateur receveur;

    @Column(name = "ouvert_le", nullable = false)
    private LocalDateTime ouvertLe;

    @Column(name = "cloture_le")
    private LocalDateTime clotureLe;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutService statut;

    @OneToOne(mappedBy = "service", fetch = FetchType.LAZY)
    private Versement versement;
}
