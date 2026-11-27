package tech.bassoum.malitrans.domain.terrain.model;

import jakarta.persistence.*;
import lombok.*;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;
import tech.bassoum.malitrans.domain.billetterie.model.Validation;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

/** Irrégularité détectée à la synchronisation, attribuée à l'agent qui a vendu ou accepté le titre. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "anomalies", indexes = {
        @Index(name = "idx_anomalie_date", columnList = "detectee_le"),
        @Index(name = "idx_anomalie_validation", columnList = "validation_id")
})
public class Anomalie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TypeAnomalie type;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "detectee_le", nullable = false)
    private LocalDateTime detecteeLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;

    @Column(name = "appareil_code", length = 16)
    private String appareilCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "affectation_id")
    private Affectation affectation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "billet_id")
    private Billet billet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validation_id")
    private Validation validation;

    @Builder.Default
    @Column(nullable = false)
    private Boolean resolue = false;

    @Column(name = "resolue_le")
    private LocalDateTime resolueLe;
}
