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

    // Montées contrôlées des trajets d'une date, par ligne et par type : [ligneNumero, type, nombre]
    @Query("""
            SELECT l.numero, v.type, COUNT(v) FROM Validation v JOIN v.affectation a JOIN a.ligne l
            WHERE a.date = :date GROUP BY l.numero, v.type
            """)
    List<Object[]> monteesParLigneEtType(@Param("date") java.time.LocalDate date);

    // Nombre d'abonnés différents ayant voyagé sur les trajets d'une date
    @Query("""
            SELECT COUNT(DISTINCT v.titreTransport.id) FROM Validation v JOIN v.affectation a
            WHERE a.date = :date AND v.type = tech.bassoum.malitrans.domain.billetterie.enums.TypeValidation.MONTEE_ABONNE
            """)
    long abonnesDistincts(@Param("date") java.time.LocalDate date);

    @Query("""
            SELECT v FROM Validation v JOIN FETCH v.affectation a JOIN FETCH a.ligne JOIN FETCH v.agent
            WHERE v.dateValidation >= :debut AND v.dateValidation < :fin ORDER BY v.dateValidation
            """)
    List<Validation> pourExport(@Param("debut") java.time.LocalDateTime debut, @Param("fin") java.time.LocalDateTime fin);
}
