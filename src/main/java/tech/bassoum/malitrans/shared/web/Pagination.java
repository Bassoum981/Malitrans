package tech.bassoum.malitrans.shared.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import tech.bassoum.malitrans.shared.exception.BusinessException;

/** Paramètres de pagination communs : page à partir de 0, taille de 1 à 100 (20 par défaut). */
public final class Pagination {

    public static final String PAGE_DEFAUT = "0";
    public static final String TAILLE_DEFAUT = "20";
    public static final int TAILLE_MAX = 100;

    private Pagination() {
    }

    public static PageRequest de(int page, int taille, Sort tri) {
        if (page < 0) {
            throw new BusinessException("Le numéro de page commence à 0.");
        }
        if (taille < 1 || taille > TAILLE_MAX) {
            throw new BusinessException("La taille de page doit être comprise entre 1 et " + TAILLE_MAX + ".");
        }
        return PageRequest.of(page, taille, tri);
    }
}
