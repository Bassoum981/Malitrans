package tech.bassoum.malitrans.utilisateur;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tech.bassoum.malitrans.domain.utilisateur.model.Administrateur;
import tech.bassoum.malitrans.support.AbstractIntegrationTest;

import java.util.function.Function;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CRUD des six types d'employés (/api/admin/employes/{type}), même scénario pour chacun :
 * création, doublon d'email, validation, lecture, liste, modification (avec et sans mot de passe), suppression, accès réservé à l'admin.
 */
class EmployesAdminIntegrationTest extends AbstractIntegrationTest {

    private static final String COMMUN = """
            "nom":"Diarra","prenom":"%s","email":"%s","telephone":"+22376000000","motDePasse":"Secret123!",
            "matricule":"%s","dateEmbauche":"2029-06-01","service":"Exploitation","salaire":150000""";

    static Stream<Arguments> typesEmployes() {
        return Stream.of(
                Arguments.of("chauffeurs", (Function<String[], String>) v -> "{" + COMMUN.formatted(v[0], v[1], v[2])
                        + ",\"numeroPermis\":\"PERM-" + v[2] + "\",\"categoriePermis\":\"D\",\"dateExpirationPermis\":\"2032-01-01\"}"),
                Arguments.of("caissiers", (Function<String[], String>) v -> "{" + COMMUN.formatted(v[0], v[1], v[2])
                        + ",\"caisseId\":\"CAISSE-" + v[2] + "\",\"zone\":\"Bamako Centre\"}"),
                Arguments.of("mecaniciens", (Function<String[], String>) v -> "{" + COMMUN.formatted(v[0], v[1], v[2])
                        + ",\"specialite\":\"Moteur\"}"),
                Arguments.of("responsables-flotte", (Function<String[], String>) v -> "{" + COMMUN.formatted(v[0], v[1], v[2])
                        + ",\"grade\":\"Chef de parc\"}"),
                Arguments.of("agents-exploitation", (Function<String[], String>) v -> "{" + COMMUN.formatted(v[0], v[1], v[2])
                        + ",\"zone\":\"Commune V\"}"),
                Arguments.of("controleurs", (Function<String[], String>) v -> "{" + COMMUN.formatted(v[0], v[1], v[2])
                        + ",\"zone\":\"Ligne 1\"}")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("typesEmployes")
    @DisplayName("CRUD employé")
    void crud(String type, Function<String[], String> corps) throws Exception {
        Administrateur admin = creerAdmin();
        String base = "/api/admin/employes/" + type;
        String suffixe = type.substring(0, 3).toUpperCase() + System.nanoTime() % 100000;
        String email = type + suffixe.toLowerCase() + "@malitrans.ml";

        Integer id = lire(post(base, corps.apply(new String[]{"Awa", email, "MAT-" + suffixe}), admin)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andReturn(), "$.id");

        post(base, corps.apply(new String[]{"Awa", email, "MAT2-" + suffixe}), admin)
                .andExpect(status().isBadRequest());
        post(base, "{\"nom\":\"\"}", admin)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors").exists());

        get(base + "/" + id, admin).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        get(base, admin).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == " + id + ")]").exists());

        put(base + "/" + id, corps.apply(new String[]{"Fatoumata", email, "MAT-" + suffixe}), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Fatoumata"));

        // Mot de passe facultatif en modification (conservé), obligatoire en création
        put(base + "/" + id, sansMotDePasse(corps.apply(new String[]{"Mariam", email, "MAT-" + suffixe})), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Mariam"));
        post(base, sansMotDePasse(corps.apply(new String[]{"Awa", "x" + email, "MAT3-" + suffixe})), admin)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.motDePasse").value("Le mot de passe est obligatoire"));

        delete(base + "/" + id, admin).andExpect(status().isNoContent());
        get(base + "/" + id, admin).andExpect(status().isNotFound());

        get(base, creerAgentExploitation()).andExpect(status().isForbidden());
    }

    private static String sansMotDePasse(String json) {
        return json.replace("\"motDePasse\":\"Secret123!\",", "");
    }
}
