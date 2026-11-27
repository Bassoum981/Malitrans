package tech.bassoum.malitrans.domain.terrain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.terrain.model.Appareil;

import java.util.List;
import java.util.Optional;

@Repository
public interface AppareilRepository extends JpaRepository<Appareil, Long> {

    Optional<Appareil> findByCode(String code);

    boolean existsByCode(String code);

    List<Appareil> findByActifTrueOrderByCode();

    List<Appareil> findAllByOrderByCode();
}
