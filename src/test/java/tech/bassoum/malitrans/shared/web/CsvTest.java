package tech.bassoum.malitrans.shared.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvTest {

    @Test
    @DisplayName("Échappement RFC 4180 : séparateur, guillemets, retours à la ligne")
    void echappement() {
        assertThat(Csv.echapper(null)).isEmpty();
        assertThat(Csv.echapper("simple")).isEqualTo("simple");
        assertThat(Csv.echapper("a;b")).isEqualTo("\"a;b\"");
        assertThat(Csv.echapper("dit \"oui\"")).isEqualTo("\"dit \"\"oui\"\"\"");
        assertThat(Csv.echapper("ligne1\nligne2")).isEqualTo("\"ligne1\nligne2\"");
    }

    @Test
    @DisplayName("Injection de formule neutralisée, nombres négatifs intacts")
    void injectionDeFormule() {
        assertThat(Csv.echapper("=HYPERLINK(\"x\")")).startsWith("\"'=");
        assertThat(Csv.echapper("+33")).isEqualTo("'+33");
        assertThat(Csv.echapper("@cmd")).isEqualTo("'@cmd");
        assertThat(Csv.echapper(-100L)).isEqualTo("-100");
    }
}
