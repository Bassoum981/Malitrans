package tech.bassoum.malitrans.domain.billetterie.model;

import jakarta.persistence.*;
import lombok.*;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.exploitation.model.Affectation;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;
import tech.bassoum.malitrans.domain.utilisateur.model.Passager;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "billets")
public class Billet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "numero_billet", unique = true, nullable = false)
    private String numeroBillet; // Identifiant unique (ex: MLT-2026-XXXX)

    @Column(name = "date_emission", nullable = false)
    private LocalDateTime dateEmission;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutBillet statut;

    // Optionnel : rempli si acheté depuis un compte mobile, null si acheté au guichet/à bord
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "passager_id", nullable = true)
    private Passager passager;

    // L'affectation (Bus + Chauffeur + Ligne + Horaire)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "affectation_id", nullable = false)
    private Affectation affectation;

    // Agent (receveur) qui a vendu le billet à bord
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendeur_id")
    private Utilisateur vendeur;

    // Annulation par contre-écriture (R7) : le billet n'est jamais supprimé
    @Column(name = "motif_annulation")
    private String motifAnnulation;

    @Column(name = "date_annulation")
    private LocalDateTime dateAnnulation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "annule_par_id")
    private Utilisateur annulePar;

    // QR signé (serveur pour une vente en ligne, appareil POS pour une vente hors ligne)
    @Column(name = "qr_code", length = 512)
    private String qrCode;

    // Vente hors ligne : code de l'appareil émetteur et date de synchronisation (R10)
    @Builder.Default
    @Column(name = "hors_ligne")
    private Boolean horsLigne = false;

    @Column(name = "appareil_code", length = 16)
    private String appareilCode;

    @Column(name = "synchronise_le")
    private LocalDateTime synchroniseLe;

    // La transaction financière associée
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "paiement_id", unique = true)
    private Paiement paiement;

    @PrePersist
    protected void onCreate() {
        if (this.dateEmission == null) {
            this.dateEmission = LocalDateTime.now();
        }
        if (this.statut == null) {
            this.statut = StatutBillet.VALIDE;
        }
    }
}
