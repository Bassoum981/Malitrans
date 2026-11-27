package tech.bassoum.malitrans.domain.billetterie.model;

import jakarta.persistence.*;
import lombok.*;
import tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

/**
 * Trace d'une montée contrôlée à bord : abonné scanné ou billet transféré après panne.
 * Base du calcul de fréquentation et de remplissage.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "validations", indexes = {
        @Index(name = "idx_validation_affectation", columnList = "affectation_id"),
        @Index(name = "idx_validation_billet", columnList = "billet_id"),
        @Index(name = "idx_validation_titre", columnList = "titre_transport_id"),
        @Index(name = "idx_validation_reference", columnList = "reference_externe")
})
public class Validation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TypeValidation type;

    @Column(name = "date_validation", nullable = false)
    private LocalDateTime dateValidation;

    // Trajet sur lequel la montée a eu lieu
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "affectation_id", nullable = false)
    private Affectation affectation;

    // Agent (receveur) qui a effectué le contrôle
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;

    // Renseigné pour un TRANSFERT_BILLET
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "billet_id")
    private Billet billet;

    // Montée enregistrée hors ligne puis synchronisée (R10)
    @Builder.Default
    @Column(name = "hors_ligne")
    private Boolean horsLigne = false;

    @Column(name = "appareil_code", length = 16)
    private String appareilCode;

    // Clé d'idempotence de la synchronisation : {codeAppareil}:{idLocal}
    @Column(name = "id_externe", unique = true, length = 100)
    private String idExterne;

    // Numéro de billet ou code d'abonnement scanné (permet de rattacher un billet synchronisé plus tard)
    @Column(name = "reference_externe", length = 64)
    private String referenceExterne;

    // Renseigné pour une MONTEE_ABONNE
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "titre_transport_id")
    private TitreTransport titreTransport;
}
