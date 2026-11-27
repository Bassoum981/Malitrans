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
}
