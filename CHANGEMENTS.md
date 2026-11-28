# Changements — environnement de dev et apps mobiles

Ce document résume ce qui a été ajouté au backend et aux deux apps Flutter
(`malitrans_controller_app`, `malitrans_passager_app`).

> **Aucun contrat d'API n'a changé** : pas de nouvel endpoint, de DTO modifié ni de statut HTTP différent.
> Avec MySQL, le backend se comporte exactement comme avant.

---

## 1. Backend (ce dépôt)

### 1.1 Base H2 locale, facultative

Le profil `h2` permet de lancer l'API **sans MySQL**, avec une base enregistrée dans un fichier.
**MySQL reste la base par défaut** : rien ne change tant que le profil `h2` n'est pas activé.

| Fichier | Changement |
| :--- | :--- |
| `pom.xml` | Ajout de `com.h2database:h2` (runtime) et `spring-boot-h2console` |
| `src/main/resources/application-h2.properties` | **Nouveau** : base `jdbc:h2:file:./data/malitrans_db` (mode MySQL), console H2 |
| `src/main/resources/application.properties` | Retrait de `spring.jpa.database-platform=MySQLDialect` : Hibernate détecte le dialecte tout seul (MySQL ou H2). Aucun effet sur MySQL. |
| `shared/config/SecurityConfig.java` | `/h2-console/**` accessible sans token, et pages autorisées dans des iframes du même site (`frameOptions.sameOrigin`). La console n'est active qu'avec le profil `h2` ; sinon cette route répond 404. |
| `.gitignore` | Ignore `/data/` (base H2) et `/config/application.properties` (réglages locaux) |

**Pour utiliser H2 en local** : créer `config/application.properties` à la racine du projet.
Ce fichier n'est pas versionné, et Spring Boot le lit automatiquement depuis le dossier de travail.

```properties
spring.profiles.active=h2
```

Une autre option : lancer avec `SPRING_PROFILES_ACTIVE=h2` (variable d'environnement de la configuration IntelliJ).

- Console H2 : http://localhost:8080/h2-console. URL JDBC `jdbc:h2:file:./data/malitrans_db`, utilisateur `sa`, sans mot de passe.
- Le dossier de travail de la configuration IntelliJ doit être la racine du projet, sinon une autre base vide est créée.

### 1.2 Script de données de test

`scripts/seed_dev.py` remplit une base vide (H2 **ou** MySQL) en passant par l'API admin.
Il ne demande que Python 3 standard, et le backend doit être démarré.

```bash
python3 scripts/seed_dev.py                # http://localhost:8080 par défaut
python3 scripts/seed_dev.py --url http://autre-hote:8080
```

Ce qu'il crée (ou réutilise s'il existe déjà : **relançable sans doublon**) :

| Élément | Détail |
| :--- | :--- |
| Comptes | `controleur@malitrans.ml`, `caissier@malitrans.ml`, `chauffeur1@` / `chauffeur2@malitrans.ml`, `passager@malitrans.ml` — mot de passe **`Secret123!`** |
| Réseau | Lignes `L-1` (250 FCFA) et `L-2` (300 FCFA), 4 arrêts chacune |
| Flotte | Bus `BKO-1001-ML` et `BKO-1002-ML` |
| Trajets du jour | Sur chaque ligne : un trajet ouvert maintenant et un plus tard (seulement si la ligne n'a aucun trajet aujourd'hui) |
| Abonnement | Offre « Pass mensuel » (5 000 FCFA, 30 jours) et un abonnement actif pour le passager |

Il utilise le compte admin créé par `AdminInitializer` (`admin@malitrans.ml` / `Admin123!`).
Les trajets sont créés autour de l'heure de lancement : relancer le script un autre jour pour avoir des trajets ouverts.

---

## 2. App contrôleur (`malitrans_controller_app`)

L'app suit maintenant le parcours du receveur (`docs/API.md` §4.3) :

- **Connexion** réservée à `ROLE_CONTROLEUR`. Un 403 (token expiré, compte suspendu) renvoie à la connexion.
- **Service receveur** : ouverture, puis clôture avec le montant à remettre au caissier.
- **Choix du trajet** du jour : il sert à toutes les ventes et à tous les contrôles.
- **Vente** en espèces au tarif de la ligne. Le ticket imprime le `qrCode` signé MT1 ; l'impression est encore simulée à l'écran.
- **Contrôle** par scan caméra (`mobile_scanner`) ou saisie : billet ou abonnement selon le QR, avec `?affectationId=`.
- **Signalement de panne** (interruption du trajet).

**Mode hors ligne** (`docs/API.md` §6–7) :

- **Enrôlement** : au premier lancement, l'app génère une paire Ed25519 ; la clé privée reste dans le stockage sécurisé.
  Dans *Service › Mode hors ligne › Configurer ce terminal*, l'app affiche la clé publique.
  L'admin l'enregistre avec `POST /api/admin/appareils` (`{ "code": "P01", "clePublique": "MCow..." }`),
  puis le receveur saisit le code dans l'app.
  En mode debug, la clé publique est aussi écrite dans les logs (`MALITRANS_CLE_PUBLIQUE_POS=…`).
- **Données embarquées** : chargées à l'ouverture du service.
- **Sans réseau** :
  - la vente est signée par le terminal (`MLT-{code}-{compteur}`) ;
  - le contrôle se fait localement : signature, abonnements, transferts après panne.
- **File d'attente** : persistante sur le téléphone, synchronisée automatiquement au retour du réseau
  (`/api/sync/ventes`, puis `/api/sync/validations`).
- **Garde-fous** : la clôture du service et la déconnexion sont bloquées tant qu'il reste des éléments à envoyer.

Nouvelles dépendances : `mobile_scanner`, `cryptography`, `path_provider`. Lancer `flutter pub get`.

## 3. App passager (`malitrans_passager_app`)

- **Mon pass** : carte d'abonnement avec le **QR signé MT1** (`GET /api/titres-transport/{code}/qr`).
  Il est mis en cache pour rester affichable sans réseau, et rafraîchi à chaque ouverture (validité 48 h).
- **Plus d'achat dans l'app** : l'appel à `/souscrire`, réservé au caissier, est supprimé.
  Sans abonnement, l'app affiche l'offre et explique l'achat en agence.
- **Lignes** : recherche ; détail avec les départs du jour, l'affluence et la frise des arrêts.
- **Activité** : historique des abonnements et des billets rattachés au compte.
- **Compte** : inscription, modification des informations et du mot de passe, déconnexion, suppression.
- **Technique** :
  - passage à **Riverpod 3** ;
  - connexion réservée à `ROLE_PASSAGER` ;
  - lancer `flutter pub get`.

## 4. Lancer les apps contre un backend local

L'URL de l'API se passe au lancement :

```bash
# Émulateur Android (10.0.2.2 = la machine hôte)
flutter run --dart-define=MALITRANS_API_URL=http://10.0.2.2:8080/api

# Téléphone branché en USB
adb reverse tcp:8080 tcp:8080
flutter run --dart-define=MALITRANS_API_URL=http://127.0.0.1:8080/api
```

Dans Android Studio, ajouter ce `--dart-define` dans *Run configuration › Additional run args*.
Le HTTP non chiffré est autorisé **en debug uniquement** (`android/app/src/debug/AndroidManifest.xml`).

Les deux apps partagent le même système de design dans `lib/core/ui/` :
- `motion.dart` : ressorts et retour d'appui immédiat ;
- `components.dart` : boutons, listes groupées, matériaux translucides ;
- `page.dart` : pages à grand titre et feuilles qui montent depuis le bas.
