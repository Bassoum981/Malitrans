package tech.bassoum.malitrans.domain.billetterie.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;

import java.util.List;
import java.util.Optional;

@Repository
public interface BilletRepository extends JpaRepository<Billet, Long> {

    Optional<Billet> findByNumeroBillet(String numeroBillet);

    List<Billet> findByPassagerIdOrderByDateEmissionDesc(Long passagerId);

    List<Billet> findByAffectationId(Long affectationId);

    boolean existsByAffectationId(Long affectationId);

    // Billets d'un statut donné pour plusieurs trajets en une requête : [affectationId, nombre]
    @Query("""
            SELECT b.affectation.id, COUNT(b) FROM Billet b
            WHERE b.affectation.id IN :affectationIds AND b.statut = :statut
            GROUP BY b.affectation.id
            """)
    List<Object[]> compterParAffectation(@Param("affectationIds") List<Long> affectationIds,
                                         @Param("statut") StatutBillet statut);

    // Recettes billets d'une période par ligne : [ligneNumero, ligneNom, nombre, montant]
    @Query("""
            SELECT l.numero, l.nom, COUNT(b), SUM(p.montant) FROM Billet b
            JOIN b.paiement p JOIN b.affectation a JOIN a.ligne l
            WHERE b.statut = :statut AND p.date >= :debut AND p.date < :fin
            GROUP BY l.id, l.numero, l.nom
            ORDER BY l.numero
            """)
    List<Object[]> recettesParLigne(@Param("debut") java.time.LocalDateTime debut, @Param("fin") java.time.LocalDateTime fin,
                                    @Param("statut") StatutBillet statut);

    // Billets d'un statut vendus sur une période : [nombre, montant]
    @Query("""
            SELECT COUNT(b), COALESCE(SUM(p.montant), 0) FROM Billet b JOIN b.paiement p
            WHERE b.statut = :statut AND p.date >= :debut AND p.date < :fin
            """)
    List<Object[]> totalParStatut(@Param("debut") java.time.LocalDateTime debut, @Param("fin") java.time.LocalDateTime fin,
                                  @Param("statut") StatutBillet statut);
}
