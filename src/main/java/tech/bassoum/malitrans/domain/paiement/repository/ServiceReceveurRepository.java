package tech.bassoum.malitrans.domain.paiement.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.paiement.model.ServiceReceveur;

import java.util.List;
import java.util.Optional;

@Repository
public interface ServiceReceveurRepository extends JpaRepository<ServiceReceveur, Long> {

    Optional<ServiceReceveur> findFirstByReceveurIdAndStatut(Long receveurId, StatutService statut);

    boolean existsByReceveurIdAndStatut(Long receveurId, StatutService statut);

    List<ServiceReceveur> findByStatutOrderByClotureLeAsc(StatutService statut);

    // Service non versé du receveur couvrant l'instant d'une vente hors ligne
    @org.springframework.data.jpa.repository.Query("""
            SELECT s FROM ServiceReceveur s
            WHERE s.receveur.id = :receveurId AND s.statut <> tech.bassoum.malitrans.domain.paiement.enums.StatutService.VERSE
              AND s.ouvertLe <= :instant AND (s.clotureLe IS NULL OR s.clotureLe >= :instant)
            ORDER BY s.ouvertLe DESC
            """)
    List<ServiceReceveur> servicesCouvrant(@org.springframework.data.repository.query.Param("receveurId") Long receveurId,
                                           @org.springframework.data.repository.query.Param("instant") java.time.LocalDateTime instant);

    long countByStatut(StatutService statut);
}
