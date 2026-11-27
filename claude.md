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
- **Tests** : tests d'intégration sur un MySQL éphémère **Testcontainers** (Docker requis, pas besoin du MySQL local). Classes `*IntegrationTest` héritant de `support/AbstractIntegrationTest` (contexte complet + MockMvc, rollback par test, helpers `creerControleur()`, `creerTrajet(...)`, `post(url, json, utilisateur)`…).
- **Heure** : les services métier utilisent le bean `Clock` (`HorlogeConfig`), jamais `LocalDateTime.now()` sans argument. En test, l'horloge est figée au `JOUR` de référence (15/01/2030, 10:00) et réglable via `maintenant(h, m)`.
- Après suppression d'une classe, faire `./mvnw clean ...` : un `.class` résiduel dans `target/` fait échouer le démarrage du contexte.
- **Guide d'intégration frontend : `docs/API.md`** (parcours par application, référence des 96 endpoints, formats, erreurs, QR MT1, protocole hors ligne). À mettre à jour à chaque ajout ou modification d'endpoint.
- Swagger UI : `http://localhost:8080/swagger-ui.html` (OpenAPI : `/v3/api-docs`, schéma bearer JWT dans `OpenApiConfig`). springdoc **3.x** obligatoire avec Spring Boot 4 (la 2.x plante à l'exécution).
- `./mvnw test` génère `target/api-couverture.md` (endpoints déclarés vs appelés par les tests, via `support/RegistreApi`) et `target/api-exemples.md` (requêtes/réponses réelles). Objectif : 100 % de couverture des endpoints.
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
    ├── paiement/      # Paiements immuables, services des receveurs, versements
    ├── rapport/       # Recettes du jour, écarts de caisse (lecture seule, croise billetterie et paiement)
    ├── terrain/       # Terminaux POS, synchronisation hors ligne, anomalies d'audit
    └── maintenance/   # Pannes, maintenances (modèles uniquement)
```

Chaque domaine suit `api/` (contrôleurs `XxxApi`) → `service/` (`@Transactional`, mapping entité→DTO) → `repository/` (Spring Data JPA), avec `dto/`, `model/`, `enums/`. Le mapping est fait à la main (méthode privée `mapToResponse` dans le service, ou un `@Component` mapper comme `PassagerMapper`) — pas de MapStruct. Les DTOs mélangent `record` (billetterie) et classes Lombok `@Builder` (utilisateur) : suivre le style du domaine touché.

### Utilisateurs (héritage JPA `JOINED`)

`Utilisateur` (abstract, table `utilisateurs`, implémente `UserDetails`, username = email) → `Passager`, `Administrateur`, `Employe` (table `employes`, `matricule` unique) → `Chauffeur`, `Caissier`, `Controleur`, `Mecanicien`, `ResponsableFlotte`, `AgentExploitation`. Utiliser `@SuperBuilder` sur toute la hiérarchie. Les CRUD employés sont regroupés dans `EmployeAdminApi` (`/api/admin/employes/{type}`), un service par type.

### Sécurité

- JWT stateless : `POST /api/auth/login` → `JwtResponseDto` ; filtre `JwtAuthenticationFilter` avant `UsernamePasswordAuthenticationFilter`. Secret et durée définis dans `application.properties` (`application.security.jwt.secret-key` / `application.security.jwt.expiration`), injectés par `@Value` sans valeur par défaut.
- **Matrice d'accès par route centralisée dans `SecurityConfig`** (publiques : `POST /api/auth/connexion`, `POST /api/auth/passagers/inscription`, Swagger). Toute nouvelle route doit y être ajoutée ; sinon elle tombe sur `anyRequest().authenticated()`.
- **Le filtre JWT vérifie l'état du compte** (`isEnabled` + `isAccountNonLocked`) : un compte suspendu (`POST /api/admin/utilisateurs/{id}/suspendre|reactiver`, ADMIN) perd l'accès immédiatement, même avec un token valide.
- Appartenance des données (un passager n'accède qu'à ses billets, titres et compte ; un passager achète toujours pour lui-même) : `shared/security/AccesService`, appelé dans les contrôleurs avec `@AuthenticationPrincipal Utilisateur courant`.
- `@EnableMethodSecurity` est actif : contrôle d'accès par `@PreAuthorize("hasRole('XXX')")` sur les endpoints (aujourd'hui seul `EmployeAdminApi` est protégé par rôle ; les autres APIs exigent seulement un token).
- `Utilisateur.getAuthorities()` ajoute le préfixe `ROLE_` s'il manque : `RESPONSABLE_FLOTTE` et `AGENT_EXPLOITATION` sont stockés sans préfixe (colonne MySQL `ENUM`, valeur exposée telle quelle dans `JwtResponseDto.role`) mais deviennent `ROLE_RESPONSABLE_FLOTTE` / `ROLE_AGENT_EXPLOITATION` côté Spring Security. Ne pas renommer les valeurs de l'enum (casse les données existantes et les clients).

### Règles métier (modèle « vente à bord »)

Référence complète : `roadmap.md` §2 (règles R1–R10). Points structurants pour le code :

- **Paiement en espèces uniquement** (`ModePaiement.ESPECES`), mobile money hors MVP.
- **Le contrôleur (`ROLE_CONTROLEUR`) est le receveur** : il vend les billets à bord et scanne les abonnements. Le passager n'achète rien via l'API.
- **Abonnements vendus en agence** par le caissier (`ROLE_CAISSIER`).
- Fenêtre de montée centralisée dans `HoraireTrajetService.verifierMonteeOuverte` : de `heureDebut - malitrans.billetterie.tolerance-avant-depart-minutes` à `heureFin`, hors trajets `TERMINE`/`INTERROMPU`. Toute règle « pendant le trajet » doit passer par ce service.

### Exploitation

- Une `Affectation` = **un trajet** (date + heure début/fin), statut `StatutTrajet` : `PLANIFIE → EN_COURS → TERMINE`, ou `INTERROMPU`. **Un trajet ne s'annule jamais.**
- Création : `heureFin > heureDebut`, pas de chevauchement de créneau pour un même chauffeur ou véhicule à la même date, véhicule `EN_PANNE`/`EN_MAINTENANCE` refusé. Statut toujours initialisé à `PLANIFIE`. Suppression refusée si des billets existent.
- `GET /api/trajets` (`TrajetApi`) : vue apps sans données du chauffeur, filtres `ligneId`, `date` (défaut aujourd'hui), `aVenir` (défaut true). La **capacité est un indicateur** (billets vendus + montées contrôlées, `placesRestantes`, `surcharge`), jamais un blocage.
- Cycle de vie : `POST /api/trajets/{id}/demarrer` (PLANIFIE → EN_COURS, dès l'ouverture de la fenêtre) et `/terminer` (EN_COURS → TERMINE) par le chauffeur (ses trajets uniquement), l'agent d'exploitation ou l'admin. Espace chauffeur : `GET /api/chauffeur/trajets?date=`.
- Réaffectation : `PUT /api/admin/affectations/{id}` réservé aux trajets `PLANIFIE` sans billet (chevauchement calculé en excluant le trajet lui-même via `exclureId`). `GET /api/admin/affectations/a-reaffecter` liste les trajets planifiés dont le bus est `EN_PANNE`/`EN_MAINTENANCE`.
- Véhicules : `PUT /api/admin/vehicules/{id}` (`VehiculeRequestDto`) et `PATCH /{id}/etat`. Les GET/POST existants exposent encore l'entité `Vehicule` (dette assumée pour ne pas casser le back-office).
- Réseau : `GET /api/lignes` et `/api/lignes/{id}` (détail avec arrêts ordonnés) pour les apps ; arrêts gérés via `POST /api/admin/lignes/{id}/arrets` et `/api/admin/arrets/{id}` (position unique par ligne). Numéro de ligne unique ; suppression de ligne refusée si des trajets y sont rattachés.
- `POST /api/trajets/{id}/interrompre` (panne en route) : trajet `INTERROMPU` + `interrompuLe`, véhicule `EN_PANNE`, création d'une `Panne`. Un chauffeur ne peut interrompre que ses propres trajets.

### Billetterie

- **Billet** : vendu à bord (`POST /api/billets/acheter`, rôle CONTROLEUR) pendant la fenêtre de montée, émis directement `VALIDE`, tarif = `ligne.tarif`, passager optionnel, `vendeur` = agent connecté. Statuts : `VALIDE`, `ANNULE` uniquement.
- **Scan billet** (`POST /api/billets/controler/{numero}?affectationId=`) : **non consommant**. Accepté sur son propre trajet, ou **une seule fois** en transfert sur un trajet suivant de la même ligne le même jour si son trajet d'origine est `INTERROMPU` (trace `Validation` de type `TRANSFERT_BILLET`). Réponse `ControleBilletResponseDto` (`transfert`, `message`, `billet`).
- **Annulation** (`POST /api/billets/{id}/annuler`, CAISSIER/ADMIN) : contre-écriture avec motif, auteur et date ; un billet n'est **jamais supprimé**.
- **TitreTransport** (abonnement) : vendu/renouvelé par le caissier (`POST /api/titres-transport/souscrire`), rattaché à un `Passager`, code `PASS-...`, `montantPaye` figé. Scan (`POST /api/titres-transport/controler/{code}?affectationId=`) : vérifie statut et période, enregistre une `Validation` `MONTEE_ABONNE` ; refusé si déjà présenté sur ce trajet (anti-partage).
- **`Validation`** : trace des montées contrôlées (abonnés, transferts), base de la fréquentation.

### Cash traçable (domaine `paiement`)

- **`Paiement` est `@Immutable`** (Hibernate ignore toute mise à jour) : agent encaisseur (`encaissePar`), `service` du receveur (null pour un abonnement en agence), `ModePaiement`, `StatutPaiement.ENCAISSE`. Une erreur se corrige en annulant le **billet**, jamais le paiement.
- **`ServiceReceveur`** : `OUVERT → CLOTURE → VERSE` (`/api/services-receveur`). Un receveur ne vend que si son service est `OUVERT` (`ServiceReceveurService.exigerServiceOuvert`) ; un seul service ouvert, et pas de nouveau service tant que le précédent n'est pas versé. Le caissier/admin peut clôturer à sa place.
- **`Versement`** (`@Immutable`, un par service) : `montantAttendu` calculé (paiements du service hors billets annulés), `montantRemis` saisi par le caissier, `ecart = remis - attendu`, commentaire obligatoire si écart ≠ 0. Après `VERSE`, les billets du service ne sont plus annulables.
- **Rapports** (`/api/rapports`) : `recettes?date=` (CAISSIER/ADMIN, par agent et par ligne, billets annulés), `ecarts?du=&au=` (ADMIN).
- **Tableau de bord** (`GET /api/rapports/tableau-de-bord?date=`, ADMIN, `TableauDeBordService`) : une seule réponse agrégée (recettes et variation vs veille, trajets par statut et interrompus, fréquentation par ligne, taux de montées = montées / capacité — peut dépasser 100 % en urbain —, caisse, anomalies, flotte, tendance 7 jours). Le rendu est fait par le back-office Laravel.
- **Exports CSV** (`GET /api/rapports/exports/{ventes|versements|validations}.csv?du=&au=`, ADMIN, 92 jours max) via `shared/web/Csv` : séparateur `;`, BOM UTF-8 (Excel FR), échappement RFC 4180, neutralisation des formules (injection CSV).

### Terrain hors ligne (domaine `terrain`, règle R10)

- **QR signés Ed25519**, format `MT1|…|{signataire}.{signature}` défini dans `QrCodeService` (billet `B`, abonnement `A`, dates en secondes epoch). `SRV` = serveur (`SignatureService`, clés `malitrans.qr.*` dans `application.properties`) ; sinon code de l'`Appareil` émetteur, vérifié avec sa clé publique. Billet en ligne et abonnement (`GET /api/titres-transport/{code}/qr`, validité `malitrans.qr.validite-abonnement-heures`) sont signés par le serveur.
- **`Appareil`** : enrôlé par l'admin (`/api/admin/appareils`) avec sa clé publique ; révocable. Billets hors ligne numérotés `MLT-{code}-{compteur}`, `dernierCompteur` renvoyé pour reprise de numérotation.
- **Synchronisation** (`/api/sync/ventes`, `/api/sync/validations`, rôle CONTROLEUR) : **idempotente** (vente = numéro de billet ; validation = `{codeAppareil}:{idLocal}` dans `Validation.idExterne`). Une vente signée est **toujours enregistrée** (espèces encaissées) ; seules les données invalides/falsifiées sont `REJETE`. Les irrégularités créent des **`Anomalie`** (`TypeAnomalie`) attribuées à l'agent, consultables via `GET /api/rapports/anomalies`.
- Transfert hors ligne d'un billet pas encore synchronisé : `Validation` sans billet + anomalie `BILLET_INCONNU`, **résolue automatiquement** quand la vente arrive (rattachement par `referenceExterne`, puis contrôle du transfert rejoué). Délai max : `malitrans.billetterie.delai-transfert-hors-ligne-minutes` (90).
- **Données embarquées** (`GET /api/sync/donnees-embarquees?appareilCode=`) : trajets du jour, clés publiques serveur et appareils, délais, abonnements suspendus.

### Conventions transverses

- **Pagination** : `shared/web/PageResponseDto` (`contenu`, `page`, `taille`, `totalElements`, `totalPages`) et `Pagination.de(page, taille, tri)` (page ≥ 0, taille 1–100, défaut 20). Utilisée par `GET /api/admin/affectations` (filtres `date`, `ligneId`), `GET /api/auth/passagers`, `GET /api/titres-transport`. Ne jamais exposer `Page` de Spring Data directement.
- Abonnements : `POST /api/titres-transport/{code}/suspendre|reactiver` (CAISSIER/ADMIN) ; un titre expiré ne peut pas être réactivé.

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
