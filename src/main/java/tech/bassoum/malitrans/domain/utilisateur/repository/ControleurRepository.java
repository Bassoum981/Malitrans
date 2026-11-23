package tech.bassoum.malitrans.domain.utilisateur.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;

@Repository
public interface ControleurRepository extends JpaRepository<Controleur, Long> {
    boolean existsByEmail(String email);
}