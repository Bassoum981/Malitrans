package tech.bassoum.malitrans.domain.billetterie.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tech.bassoum.malitrans.domain.billetterie.model.Billet;
import tech.bassoum.malitrans.domain.billetterie.model.TitreTransport;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.security.SignatureService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Format des QR codes signés (version MT1). Le contenu signé précède le point, la signature le suit :
 * <pre>
 * Billet     : MT1|B|{numeroBillet}|{affectationId}|{ligneId}|{montant}|{emissionEpochSec}|{signataire}.{signature}
 * Abonnement : MT1|A|{codeTitre}|{passagerId}|{debutEpochSec}|{finEpochSec}|{expireEpochSec}|SRV.{signature}
 * </pre>
 * signataire = SRV (serveur) ou code de l'appareil POS émetteur. Les dates sont en secondes epoch (sans ambiguïté de fuseau).
 */
@Service
@RequiredArgsConstructor
public class QrCodeService {

    public static final String VERSION = "MT1";
    public static final String SIGNATAIRE_SERVEUR = "SRV";

    private final SignatureService signatureService;
    private final Clock clock;

    @Value("${malitrans.qr.validite-abonnement-heures}")
    private long validiteAbonnementHeures;

    public enum TypeQr { BILLET, ABONNEMENT }

    /** QR décodé (signature non encore vérifiée). */
    public record QrDecode(TypeQr type, String reference, long id1, long id2, long montant,
                           LocalDateTime date1, LocalDateTime date2, LocalDateTime expire,
                           String signataire, String contenu, String signature) {
        // Billet : reference = numéro, id1 = affectationId, id2 = ligneId, date1 = émission
        // Abonnement : reference = code titre, id1 = passagerId, date1 = début, date2 = fin, expire = fin de validité du QR
    }

    public String qrBilletServeur(Billet billet) {
        String contenu = String.join("|", VERSION, "B", billet.getNumeroBillet(),
                String.valueOf(billet.getAffectation().getId()),
                String.valueOf(billet.getAffectation().getLigne().getId()),
                String.valueOf(Math.round(billet.getPaiement().getMontant())),
                String.valueOf(epoch(billet.getDateEmission())),
                SIGNATAIRE_SERVEUR);
        return contenu + "." + signatureService.signerParServeur(contenu);
    }

    /** QR d'abonnement à validité courte (anti-partage de captures d'écran), plafonnée à la fin du titre. */
    public String qrAbonnement(TitreTransport titre) {
        LocalDateTime expire = LocalDateTime.now(clock).plusHours(validiteAbonnementHeures);
        if (expire.isAfter(titre.getDateFin())) {
            expire = titre.getDateFin();
        }
        String contenu = String.join("|", VERSION, "A", titre.getCodeTitre(),
                String.valueOf(titre.getPassager().getId()),
                String.valueOf(epoch(titre.getDateDebut())),
                String.valueOf(epoch(titre.getDateFin())),
                String.valueOf(epoch(expire)),
                SIGNATAIRE_SERVEUR);
        return contenu + "." + signatureService.signerParServeur(contenu);
    }

    public QrDecode decoder(String qr) {
        if (qr == null) {
            throw new BusinessException("QR code absent.");
        }
        int point = qr.lastIndexOf('.');
        if (point <= 0 || point == qr.length() - 1) {
            throw new BusinessException("QR code mal formé : signature absente.");
        }
        String contenu = qr.substring(0, point);
        String signature = qr.substring(point + 1);
        String[] c = contenu.split("\\|", -1);
        try {
            if (c.length == 8 && VERSION.equals(c[0]) && "B".equals(c[1])) {
                return new QrDecode(TypeQr.BILLET, c[2], Long.parseLong(c[3]), Long.parseLong(c[4]), Long.parseLong(c[5]),
                        date(Long.parseLong(c[6])), null, null, c[7], contenu, signature);
            }
            if (c.length == 8 && VERSION.equals(c[0]) && "A".equals(c[1])) {
                return new QrDecode(TypeQr.ABONNEMENT, c[2], Long.parseLong(c[3]), 0, 0,
                        date(Long.parseLong(c[4])), date(Long.parseLong(c[5])), date(Long.parseLong(c[6])),
                        c[7], contenu, signature);
            }
        } catch (NumberFormatException e) {
            throw new BusinessException("QR code mal formé : champ numérique invalide.");
        }
        throw new BusinessException("QR code mal formé ou version inconnue.");
    }

    public boolean signatureValide(QrDecode qr, String clePubliqueSignataire) {
        return clePubliqueSignataire != null && signatureService.verifier(qr.contenu(), qr.signature(), clePubliqueSignataire);
    }

    public String clePubliqueServeur() {
        return signatureService.clePubliqueServeur();
    }

    private long epoch(LocalDateTime dateHeure) {
        return dateHeure.atZone(clock.getZone()).toEpochSecond();
    }

    private LocalDateTime date(long epochSecondes) {
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSecondes), zone());
    }

    private ZoneId zone() {
        return clock.getZone();
    }
}
