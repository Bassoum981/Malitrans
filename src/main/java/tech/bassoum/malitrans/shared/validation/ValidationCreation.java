package tech.bassoum.malitrans.shared.validation;

/**
 * Groupe de validation appliqué uniquement à la création d'une ressource.
 *
 * <p>Usage : {@code @NotBlank(groups = ValidationCreation.class)} sur le champ, et
 * {@code @Validated({Default.class, ValidationCreation.class})} sur le corps du POST.
 * Le PUT garde {@code @Valid} (groupe {@code Default}) : le champ y devient facultatif.</p>
 */
public interface ValidationCreation {
}
