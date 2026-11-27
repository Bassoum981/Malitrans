package tech.bassoum.malitrans.domain.billetterie.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation;
import tech.bassoum.malitrans.domain.billetterie.model.Validation;

import java.util.List;

@Repository
public interface ValidationRepository extends JpaRepository<Validation, Long> {

    boolean existsByBilletIdAndType(Long billetId, TypeValidation type);

    boolean existsByTitreTransportIdAndAffectationId(Long titreTransportId, Long affectationId);

    // Montées contrôlées (abonnés + transferts) pour plusieurs trajets : [affectationId, nombre]
    @Query("""
            SELECT v.affectation.id, COUNT(v) FROM Validation v
            WHERE v.affectation.id IN :affectationIds
            GROUP BY v.affectation.id
            """)
    List<Object[]> compterParAffectation(@Param("affectationIds") List<Long> affectationIds);

    boolean existsByIdExterne(String idExterne);

    boolean existsByBilletIdAndTypeAndIdNot(Long billetId, TypeValidation type, Long id);

    List<Validation> findByReferenceExterneAndBilletIsNull(String referenceExterne);
}
