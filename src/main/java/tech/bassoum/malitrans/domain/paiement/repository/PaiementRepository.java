package tech.bassoum.malitrans.domain.paiement.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.paiement.model.Paiement;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    Optional<Paiement> findByReference(String reference);

    /**
     * Encaissements d'un service hors billets annulés : [nombre, montant].
     * C'est le montant que le receveur doit verser.
     */
    @Query("""
            SELECT COUNT(p), COALESCE(SUM(p.montant), 0) FROM Paiement p
            WHERE p.service.id = :serviceId
              AND NOT EXISTS (SELECT 1 FROM Billet b WHERE b.paiement = p AND b.statut = :annule)
            """)
    List<Object[]> totalEncaisseParService(@Param("serviceId") Long serviceId,
                                           @Param("annule") StatutBillet annule);

    /**
     * Recettes d'une période par agent encaisseur, hors billets annulés :
     * [agentId, prénom, nom, typePaiement, nombre, montant].
     */
    @Query("""
            SELECT a.id, a.prenom, a.nom, p.typePaiement, COUNT(p), SUM(p.montant) FROM Paiement p
            LEFT JOIN p.encaissePar a
            WHERE p.date >= :debut AND p.date < :fin
              AND NOT EXISTS (SELECT 1 FROM Billet b WHERE b.paiement = p AND b.statut = :annule)
            GROUP BY a.id, a.prenom, a.nom, p.typePaiement
            ORDER BY a.nom, a.prenom
            """)
    List<Object[]> recettesParAgent(@Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin,
                                    @Param("annule") StatutBillet annule);
}
