package tech.bassoum.malitrans.support;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;

/**
 * Terminal POS simulé : génère sa paire de clés Ed25519 et signe ses billets hors ligne
 * exactement comme le fera l'app contrôleur (format MT1).
 */
public class PosSimule {

    private final String code;
    private final KeyPair cles;
    private long compteur;

    public PosSimule(String code) {
        try {
            this.code = code;
            this.cles = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public String code() {
        return code;
    }

    public String clePublique() {
        return Base64.getEncoder().encodeToString(cles.getPublic().getEncoded());
    }

    public String prochainNumero() {
        return "MLT-" + code + "-" + (++compteur);
    }

    /** QR d'un billet vendu hors ligne. */
    public String billet(String numero, long affectationId, long ligneId, long montant, LocalDateTime emission) {
        String contenu = String.join("|", "MT1", "B", numero, String.valueOf(affectationId), String.valueOf(ligneId),
                String.valueOf(montant), String.valueOf(epoch(emission)), code);
        return contenu + "." + signer(contenu);
    }

    public String signer(String contenu) {
        try {
            Signature s = Signature.getInstance("Ed25519");
            s.initSign(cles.getPrivate());
            s.update(contenu.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(s.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static long epoch(LocalDateTime dateHeure) {
        return dateHeure.atZone(ZoneId.systemDefault()).toEpochSecond();
    }
}
