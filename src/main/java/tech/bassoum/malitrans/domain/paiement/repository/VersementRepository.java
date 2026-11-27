package tech.bassoum.malitrans.domain.paiement.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.paiement.model.Versement;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface VersementRepository extends JpaRepository<Versement, Long> {

    @Query("""
            SELECT v FROM Versement v JOIN FETCH v.service s JOIN FETCH s.receveur JOIN FETCH v.recuPar
            WHERE v.ecart <> 0 AND v.dateVersement >= :debut AND v.dateVersement < :fin
            ORDER BY v.dateVersement
            """)
    List<Versement> ecartsEntre(@Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin);

    @Query("""
            SELECT v FROM Versement v JOIN FETCH v.service s JOIN FETCH s.receveur JOIN FETCH v.recuPar
            WHERE v.dateVersement >= :debut AND v.dateVersement < :fin ORDER BY v.dateVersement
            """)
    List<Versement> entre(@Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin);
}
