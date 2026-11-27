package tech.bassoum.malitrans.domain.paiement.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Immutable;
import tech.bassoum.malitrans.domain.paiement.enums.ModePaiement;
import tech.bassoum.malitrans.domain.paiement.enums.StatutPaiement;
import tech.bassoum.malitrans.domain.paiement.enums.TypePaiement;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

/**
 * Encaissement en espèces (règle R6). IMMUABLE : Hibernate ignore toute mise à jour.
 * Une erreur de vente se corrige par l'annulation du billet (contre-écriture, R7).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Immutable
@Table(name = "paiements", indexes = {
        @Index(name = "idx_paiement_date", columnList = "date"),
        @Index(name = "idx_paiement_service", columnList = "service_id")
})
public class Paiement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Double montant;

    @Column(nullable = false)
    private LocalDateTime date;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode_paiement", nullable = false, length = 20)
    private ModePaiement modePaiement;

    @Column(unique = true, nullable = false)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutPaiement statut;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_paiement", nullable = false)
    private TypePaiement typePaiement; // BILLET ou TITRE_TRANSPORT

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "passager_id")
    private Passager passager; // Optionnel pour un billet ponctuel

    // Agent qui a encaissé : receveur (billet) ou caissier (abonnement)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "encaisse_par_id")
    private Utilisateur encaissePar;

    // Service du receveur pendant lequel le billet a été vendu (null pour un abonnement en agence)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private ServiceReceveur service;
}
