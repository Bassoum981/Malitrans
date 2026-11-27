package tech.bassoum.malitrans.domain.terrain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;
import tech.bassoum.malitrans.domain.terrain.model.Anomalie;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AnomalieRepository extends JpaRepository<Anomalie, Long> {

    List<Anomalie> findByValidationIdAndTypeAndResolueFalse(Long validationId, TypeAnomalie type);

    @Query("""
            SELECT a FROM Anomalie a JOIN FETCH a.agent
            WHERE a.detecteeLe >= :debut AND a.detecteeLe < :fin
              AND (:inclureResolues = true OR a.resolue = false)
            ORDER BY a.detecteeLe
            """)
    List<Anomalie> entre(@Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin,
                         @Param("inclureResolues") boolean inclureResolues);
}
