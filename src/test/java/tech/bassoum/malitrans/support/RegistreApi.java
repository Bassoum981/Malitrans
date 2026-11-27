package tech.bassoum.malitrans.support;

import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registre des appels d'API effectués par les tests d'intégration :
 * - couverture : quels endpoints déclarés ont réellement été atteints (contrôleur exécuté) ;
 * - exemples : première requête/réponse réussie et première erreur métier de chaque endpoint.
 * Rapports écrits à l'arrêt de la JVM : target/api-couverture.md et target/api-exemples.md.
 */
public final class RegistreApi {

    public record Exemple(String requete, String corpsRequete, int statut, String corpsReponse) {}

    private static final Set<String> DECLARES = new TreeSet<>();
    private static final Set<String> COUVERTS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Exemple> SUCCES = new ConcurrentHashMap<>();
    private static final Map<String, Exemple> ERREURS = new ConcurrentHashMap<>();
    private static volatile boolean hookInstalle;

    private RegistreApi() {
    }

    public static synchronized void declarer(Collection<String> endpoints) {
        DECLARES.addAll(endpoints);
        if (!hookInstalle) {
            hookInstalle = true;
            Runtime.getRuntime().addShutdownHook(new Thread(RegistreApi::ecrireRapports));
        }
    }

    public static void enregistrer(MvcResult resultat) {
        Object motif = resultat.getRequest().getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (motif == null) {
            return; // requête arrêtée avant le contrôleur (sécurité) : ne compte pas comme couverture
        }
        String cle = resultat.getRequest().getMethod() + " " + motif;
        COUVERTS.add(cle);
        try {
            String query = resultat.getRequest().getQueryString();
            String uri = resultat.getRequest().getMethod() + " " + resultat.getRequest().getRequestURI()
                    + (query != null ? "?" + query : "");
            byte[] contenu = resultat.getRequest().getContentAsByteArray();
            String corpsRequete = contenu != null ? new String(contenu, StandardCharsets.UTF_8).strip() : "";
            int statut = resultat.getResponse().getStatus();
            String corpsReponse = tronquer(new String(resultat.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8));
            Exemple exemple = new Exemple(uri, corpsRequete, statut, corpsReponse);
            if (statut < 300) {
                SUCCES.putIfAbsent(cle, exemple);
            } else if (statut == 400 || statut == 404) {
                ERREURS.putIfAbsent(cle, exemple);
            }
        } catch (Exception ignore) {
            // la couverture reste enregistrée même si l'exemple ne peut pas être lu
        }
    }

    public static Set<String> nonCouverts() {
        Set<String> manquants = new TreeSet<>(DECLARES);
        manquants.removeAll(COUVERTS);
        return manquants;
    }

    private static String tronquer(String texte) {
        return texte.length() > 4000 ? texte.substring(0, 4000) + "…" : texte;
    }

    private static void ecrireRapports() {
        try {
            Path cible = Path.of("target");
            Files.createDirectories(cible);
            StringBuilder couverture = new StringBuilder("# Couverture des endpoints par les tests\n\n");
            couverture.append("Couverts : ").append(DECLARES.size() - nonCouverts().size()).append(" / ").append(DECLARES.size()).append("\n\n");
            for (String e : DECLARES) {
                couverture.append(COUVERTS.contains(e) ? "- [x] " : "- [ ] ").append('`').append(e).append("`\n");
            }
            Files.writeString(cible.resolve("api-couverture.md"), couverture);

            StringBuilder exemples = new StringBuilder("# Exemples réels capturés pendant les tests\n");
            for (String e : DECLARES) {
                exemples.append("\n## ").append(e).append('\n');
                ajouter(exemples, "Succès", SUCCES.get(e));
                ajouter(exemples, "Erreur", ERREURS.get(e));
            }
            Files.writeString(cible.resolve("api-exemples.md"), exemples);
        } catch (IOException ignore) {
            // rapport indicatif : ne doit jamais faire échouer la suite
        }
    }

    private static void ajouter(StringBuilder sb, String titre, Exemple ex) {
        if (ex == null) {
            return;
        }
        sb.append("\n### ").append(titre).append(" — ").append(ex.statut()).append("\n`").append(ex.requete()).append("`\n");
        if (!ex.corpsRequete().isEmpty()) {
            sb.append("\n```json\n").append(ex.corpsRequete()).append("\n```\n");
        }
        if (!ex.corpsReponse().isEmpty()) {
            sb.append("\n```\n").append(ex.corpsReponse()).append("\n```\n");
        }
    }
}
