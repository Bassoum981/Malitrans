package tech.bassoum.malitrans.shared.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.util.Objects;
import java.util.Set;

/**
 * Contrôles d'appartenance des données (un passager n'accède qu'à ses propres ressources).
 * Les règles par rôle sur les routes sont dans SecurityConfig.
 */
@Service
public class AccesService {

    /**
     * Vérifie que l'utilisateur courant est le passager visé, ou possède l'un des rôles autorisés.
     */
    public void verifierPassagerOuRole(Long passagerId, Utilisateur courant, RoleUtilisateur... rolesAutorises) {
        if (Set.of(rolesAutorises).contains(courant.getRole())) {
            return;
        }
        if (courant.getRole() == RoleUtilisateur.ROLE_PASSAGER && Objects.equals(courant.getId(), passagerId)) {
            return;
        }
        throw new AccessDeniedException("Accès refusé à cette ressource.");
    }

    /**
     * Détermine le passager d'un achat : un passager connecté achète toujours pour lui-même ;
     * un agent (caissier, contrôleur, admin) peut indiquer un passager ou aucun (billet anonyme).
     */
    public Long resoudrePassagerAcheteur(Long passagerIdDemande, Utilisateur courant) {
        if (courant.getRole() != RoleUtilisateur.ROLE_PASSAGER) {
            return passagerIdDemande;
        }
        if (passagerIdDemande != null && !passagerIdDemande.equals(courant.getId())) {
            throw new AccessDeniedException("Un passager ne peut acheter que pour son propre compte.");
        }
        return courant.getId();
    }
}
