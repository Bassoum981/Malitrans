package tech.bassoum.malitrans.domain.terrain.model;

import jakarta.persistence.*;
import lombok.*;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDateTime;

/**
 * Terminal POS enrôlé. Sa clé privée Ed25519 ne quitte jamais l'appareil ; le serveur et les autres POS
 * vérifient ses billets avec sa clé publique. Les billets hors ligne sont numérotés MLT-{code}-{compteur}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "appareils")
public class Appareil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 16)
    private String code;

    private String libelle;

    @Column(name = "cle_publique", nullable = false, length = 512)
    private String clePublique;

    @Column(nullable = false)
    private Boolean actif;

    @Column(name = "enrole_le", nullable = false)
    private LocalDateTime enroleLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enrole_par_id")
    private Utilisateur enrolePar;

    @Column(name = "revoque_le")
    private LocalDateTime revoqueLe;

    // Plus grand compteur de billet synchronisé : permet à l'appareil de reprendre sa numérotation
    @Builder.Default
    @Column(name = "dernier_compteur", nullable = false)
    private Long dernierCompteur = 0L;
}
