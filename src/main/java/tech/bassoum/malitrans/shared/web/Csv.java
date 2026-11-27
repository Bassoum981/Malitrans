package tech.bassoum.malitrans.shared.web;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Génération CSV compatible Excel français : séparateur « ; », BOM UTF-8 (accents corrects),
 * champs échappés selon la RFC 4180, et neutralisation des formules (=, +, -, @) contre l'injection CSV.
 */
public final class Csv {

    private static final String SEPARATEUR = ";";
    private static final String BOM = "﻿";

    private final StringBuilder contenu = new StringBuilder(BOM);

    public Csv(List<String> entetes) {
        ligne(entetes.toArray());
    }

    public Csv ligne(Object... valeurs) {
        for (int i = 0; i < valeurs.length; i++) {
            if (i > 0) {
                contenu.append(SEPARATEUR);
            }
            contenu.append(echapper(valeurs[i]));
        }
        contenu.append("\r\n");
        return this;
    }

    public byte[] octets() {
        return contenu.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String echapper(Object valeur) {
        if (valeur == null) {
            return "";
        }
        String texte = valeur.toString();
        if (!texte.isEmpty() && "=+-@".indexOf(texte.charAt(0)) >= 0 && !(valeur instanceof Number)) {
            texte = "'" + texte; // empêche Excel d'interpréter une formule
        }
        if (texte.contains(SEPARATEUR) || texte.contains("\"") || texte.contains("\n") || texte.contains("\r")) {
            texte = "\"" + texte.replace("\"", "\"\"") + "\"";
        }
        return texte;
    }
}
