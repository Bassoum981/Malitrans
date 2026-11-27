package tech.bassoum.malitrans.domain.paiement.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Immutable;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

/**
 * Remise des espèces d'un service au caissier (règle R8). Immuable une fois enregistré.
 * ecart = montantRemis - montantAttendu (négatif = manque, positif = excédent).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Immutable
@Table(name = "versements")
public class Versement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id", nullable = false, unique = true)
    private ServiceReceveur service;

    @Column(name = "montant_attendu", nullable = false)
    private Double montantAttendu;

    @Column(name = "montant_remis", nullable = false)
    private Double montantRemis;

    @Column(nullable = false)
    private Double ecart;

    @Column(length = 500)
    private String commentaire;

    // Caissier qui a compté les espèces et validé l'écart
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recu_par_id", nullable = false)
    private Utilisateur recuPar;

    @Column(name = "date_versement", nullable = false)
    private LocalDateTime dateVersement;
}
