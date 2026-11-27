package tech.bassoum.malitrans.shared.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Signatures Ed25519 des QR codes : le serveur signe billets en ligne et abonnements ;
 * les terminaux POS signent leurs ventes hors ligne avec leur propre clé (vérifiée ici avec leur clé publique).
 */
@Service
public class SignatureService {

    private static final String ALGORITHME = "Ed25519";

    private final PrivateKey clePriveeServeur;
    private final String clePubliqueServeur;

    public SignatureService(@Value("${malitrans.qr.cle-privee-serveur}") String clePriveeBase64,
                            @Value("${malitrans.qr.cle-publique-serveur}") String clePubliqueBase64) {
        try {
            this.clePriveeServeur = KeyFactory.getInstance(ALGORITHME)
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(clePriveeBase64)));
            lireClePublique(clePubliqueBase64); // validation au démarrage
            this.clePubliqueServeur = clePubliqueBase64;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Clés de signature QR invalides (malitrans.qr.*)", e);
        }
    }

    /** Clé publique du serveur (Base64 X.509), distribuée aux terminaux POS. */
    public String clePubliqueServeur() {
        return clePubliqueServeur;
    }

    /** Signature Base64 URL-safe (sans padding) du contenu. */
    public String signerParServeur(String contenu) {
        try {
            Signature signature = Signature.getInstance(ALGORITHME);
            signature.initSign(clePriveeServeur);
            signature.update(contenu.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Échec de signature du QR", e);
        }
    }

    public boolean verifier(String contenu, String signatureBase64Url, String clePubliqueBase64) {
        try {
            Signature signature = Signature.getInstance(ALGORITHME);
            signature.initVerify(lireClePublique(clePubliqueBase64));
            signature.update(contenu.getBytes(StandardCharsets.UTF_8));
            return signature.verify(Base64.getUrlDecoder().decode(signatureBase64Url));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    /** Vérifie qu'une clé publique Base64 X.509 est une clé Ed25519 valide. */
    public boolean estClePubliqueValide(String clePubliqueBase64) {
        try {
            lireClePublique(clePubliqueBase64);
            return true;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private static PublicKey lireClePublique(String base64) throws InvalidKeySpecException, NoSuchAlgorithmException {
        return KeyFactory.getInstance(ALGORITHME).generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }
}
