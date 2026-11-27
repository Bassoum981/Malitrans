package tech.bassoum.malitrans.domain.maintenance.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.maintenance.model.Panne;

@Repository
public interface PanneRepository extends JpaRepository<Panne, Long> {
}
