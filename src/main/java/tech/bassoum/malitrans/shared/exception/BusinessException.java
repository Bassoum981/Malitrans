package tech.bassoum.malitrans.shared.exception;

/**
 * Violation d'une règle métier (billet déjà utilisé, siège réservé, titre expiré...) (→ HTTP 400).
 */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}
