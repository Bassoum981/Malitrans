package tech.bassoum.malitrans.shared.exception;

/**
 * Ressource demandée inexistante (→ HTTP 404).
 */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
