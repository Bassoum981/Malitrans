# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Contexte

**MaliTrans** : gestion du transport urbain au Mali (flotte, lignes, affectations, billetterie, abonnements, validation QR à bord). Ce dépôt contient **uniquement le backend Spring Boot**, qui est la source unique de vérité pour les clients externes (dépôts séparés) :

| Client | Stack | Usage de l'API |
| :--- | :--- | :--- |
| Back-office Admin & Guichet | Laravel, Livewire, Tailwind | Endpoints `/api/admin/**`, ventes guichet. Jamais d'accès direct à MySQL. |
| App Usager `mali_trans_app` | Flutter, Riverpod, Dio | Inscription/connexion, achat de billets et titres, QR code. |
| App Contrôleur `malitrans_controleur_app` | Flutter, Riverpod, Dio, `flutter_secure_storage` | Scan QR (`POST /api/billets/controler/{numeroBillet}`), émission de billets ponctuels. |

Toute modification de contrat (DTO, route, statut HTTP) impacte ces clients : la signaler explicitement.

## Commandes

```bash
./mvnw spring-boot:run                 # Lance l'API sur :8080 (MySQL requis)
./mvnw clean package                   # Build du jar (exécute les tests)
./mvnw clean package -DskipTests       # Build sans tests
./mvnw test                            # Tous les tests
./mvnw test -Dtest=NomDeLaClasseTest   # Une classe de test
./mvnw test -Dtest=NomClasse#methode   # Une seule méthode
```

- Prérequis : Java 21, MySQL sur `localhost:3306` avec la base `malitrans_db` (identifiants dans `src/main/resources/application.properties`).
- Le seul test existant (`MalitransApplicationTests.contextLoads`) démarre le contexte complet : il **échoue sans MySQL**.
- Swagger UI : `http://localhost:8080/swagger-ui.html` (OpenAPI : `/v3/api-docs`).
- Schéma géré par `spring.jpa.hibernate.ddl-auto=update` : pas de Flyway/Liquibase, les entités JPA *sont* le schéma. Diagramme de référence : `StrucutureDB.png`.
- Au démarrage, `AdminInitializer` crée l'admin par défaut `admin@malitrans.ml` s'il n'existe pas (compte de dev local, voulu).
- Projet en développement, pas en prod : la configuration locale (identifiants MySQL, secret JWT) vit volontairement dans `application.properties`. Ne pas imposer de variables d'environnement ni signaler ces valeurs comme des problèmes.

## Stack réelle

Spring Boot **4.0.x** (starters `spring-boot-starter-webmvc`, `*-test` séparés — nomenclature Boot 4), Java 21, Spring Security + JJWT 0.12, JPA/Hibernate, MySQL, Lombok, springdoc-openapi.

## Architecture

```text
tech.bassoum.malitrans/
├── shared/
│   ├── config/      # SecurityConfig, AdminInitializer
│   ├── security/    # JwtService, JwtAuthenticationFilter
│   └── exception/   # GlobalExceptionHandler, ErrorResponse
└── domain/
    ├── utilisateur/   # Comptes, rôles, auth, employés, passagers
    ├── vehicule/      # Véhicules (capacités assise/debout), dépôts
    ├── exploitation/  # Lignes, arrêts, affectations (véhicule + chauffeur + ligne + créneau)
    ├── billetterie/   # Billets ponctuels, titres de transport (abonnements), configurations d'abonnement
    ├── paiement/      # Paiements (BILLET / abonnement), pas encore d'API propre
    └── maintenance/   # Pannes, maintenances (modèles uniquement)
```

Chaque domaine suit `api/` (contrôleurs `XxxApi`) → `service/` (`@Transactional`, mapping entité→DTO) → `repository/` (Spring Data JPA), avec `dto/`, `model/`, `enums/`. Le mapping est fait à la main (méthode privée `mapToResponse` dans le service, ou un `@Component` mapper comme `PassagerMapper`) — pas de MapStruct. Les DTOs mélangent `record` (billetterie) et classes Lombok `@Builder` (utilisateur) : suivre le style du domaine touché.

### Utilisateurs (héritage JPA `JOINED`)

`Utilisateur` (abstract, table `utilisateurs`, implémente `UserDetails`, username = email) → `Passager`, `Administrateur`, `Employe` (table `employes`, `matricule` unique) → `Chauffeur`, `Caissier`, `Controleur`, `Mecanicien`, `ResponsableFlotte`, `AgentExploitation`. Utiliser `@SuperBuilder` sur toute la hiérarchie. Les CRUD employés sont regroupés dans `EmployeAdminApi` (`/api/admin/employes/{type}`), un service par type.

### Sécurité

- JWT stateless : `POST /api/auth/login` → `JwtResponseDto` ; filtre `JwtAuthenticationFilter` avant `UsernamePasswordAuthenticationFilter`. Secret et durée définis dans `application.properties` (`application.security.jwt.secret-key` / `application.security.jwt.expiration`), injectés par `@Value` sans valeur par défaut.
- **Matrice d'accès par route centralisée dans `SecurityConfig`** (publiques : `POST /api/auth/connexion`, `POST /api/auth/passagers/inscription`, Swagger). Toute nouvelle route doit y être ajoutée ; sinon elle tombe sur `anyRequest().authenticated()`.
- Appartenance des données (un passager n'accède qu'à ses billets, titres et compte ; un passager achète toujours pour lui-même) : `shared/security/AccesService`, appelé dans les contrôleurs avec `@AuthenticationPrincipal Utilisateur courant`.
- `@EnableMethodSecurity` est actif : contrôle d'accès par `@PreAuthorize("hasRole('XXX')")` sur les endpoints (aujourd'hui seul `EmployeAdminApi` est protégé par rôle ; les autres APIs exigent seulement un token).
- `Utilisateur.getAuthorities()` ajoute le préfixe `ROLE_` s'il manque : `RESPONSABLE_FLOTTE` et `AGENT_EXPLOITATION` sont stockés sans préfixe (colonne MySQL `ENUM`, valeur exposée telle quelle dans `JwtResponseDto.role`) mais deviennent `ROLE_RESPONSABLE_FLOTTE` / `ROLE_AGENT_EXPLOITATION` côté Spring Security. Ne pas renommer les valeurs de l'enum (casse les données existantes et les clients).

### Exploitation

Création d'affectation : `heureFin > heureDebut`, pas de chevauchement de créneau pour un même chauffeur ou véhicule à la même date, véhicule `EN_PANNE`/`EN_MAINTENANCE` refusé. Suppression refusée si des billets existent.

### Billetterie

- **Billet** (`BilletService`) : achat lié à une `Affectation` ; tarif = `affectation.ligne.tarif`. Passager optionnel (billet ponctuel anonyme). **Pas de notion de siège** (placement libre, assis + debout) : la vente est bloquée quand le nombre de billets `RESERVE`/`VALIDE`/`UTILISE` de l'affectation atteint `capaciteAssise + capaciteDebout` du véhicule (capacité non renseignée = vente refusée). Une `Affectation` = **un trajet** (date + heure début/fin), pas un service de plusieurs rotations. Vente refusée une fois `date + heureFin` passée. L'affectation est lue avec `findByIdForUpdate` (verrou pessimiste) pour éviter la survente en concurrence. Les abonnés (`TitreTransport`) ne consomment pas de place dans ce comptage. La règle « statuts qui occupent une place » est centralisée dans `StatutBillet.OCCUPANT_UNE_PLACE` (utilisée aussi par `TrajetService` pour les places restantes).
- **Recherche de trajets** (`TrajetApi`, `GET /api/trajets`) : vue apps sans données du chauffeur, filtres `ligneId`, `date` (défaut : aujourd'hui), `aVenir` (défaut : true = non terminés), places restantes calculées en une requête groupée.
- **Contrôle à bord** : `POST /api/billets/controler/{numeroBillet}?affectationId=` — le billet doit appartenir au trajet du contrôleur. Crée un `Paiement` de type `BILLET` puis le billet `MLT-<année>-<code>` au statut `VALIDE`. Le contrôle à bord passe `VALIDE → UTILISE` (refus si `UTILISE`/`ANNULE`).
- **TitreTransport** (abonnement) : obligatoirement rattaché à un `Passager`, code `PASS-...` pour le QR, période `dateDebut`/`dateFin`, `montantPaye` figé à la souscription, basé sur une `ConfigurationAbonnement`.

### Gestion des erreurs

Les services ne lèvent jamais de `RuntimeException` brute. Exceptions de `shared/exception`, converties par `GlobalExceptionHandler` en `ErrorResponse` JSON :

| Exception | HTTP | Usage |
| :--- | :--- | :--- |
| `ResourceNotFoundException` (ou `EntityNotFoundException`) | 404 | Entité introuvable par ID/code |
| `BusinessException` | 400 | Règle métier violée (billet déjà utilisé, siège réservé, titre expiré...) |
| `IllegalArgumentException` | 400 | Doublons / saisie invalide (email, matricule, permis...) |
| `MethodArgumentNotValidException` | 400 | `@Valid` sur DTO, détail dans `validationErrors` |
| `AuthenticationException` / `DisabledException`, `LockedException` | 401 / 403 | Login |
| `AccessDeniedException` | 403 | Rôle insuffisant |
| Autres | statut Spring MVC natif, sinon 500 générique (loggé) | |
