# Roadmap MVP — MaliTrans Backend

> Dernière mise à jour : 2026-11-27 — branche `evolution/backend-securite`

## 1. Objectif du MVP

Exploiter **1 à 2 lignes pilotes à Bamako** de bout en bout, **paiement en espèces uniquement, entièrement traçable** :

- l'**admin / agent d'exploitation** planifie les trajets (bus + chauffeur + ligne + horaire) ;
- le **contrôleur-receveur** vend les billets **à la montée** dans le bus et vérifie les abonnements, **même sans réseau** ;
- le **caissier d'agence** vend les abonnements et reçoit les versements d'espèces des receveurs ;
- l'**admin** suit les recettes, les écarts de caisse et la fréquentation.

### Hors périmètre MVP

- **Paiement mobile money** (reporté en v1.1 : intégration agrégateur trop complexe pour le pilote)
- Achat de billet ou d'abonnement depuis l'app usager (pas de paiement en ligne)
- Contrôleurs volants (le receveur est le seul agent à bord)
- Maintenance complète (parcours mécanicien, historique, coûts)
- Suivi GPS temps réel, itinéraires multi-lignes avec correspondances
- Notifications push, fidélité, multi-langue

---

## 2. Règles métier validées

| # | Règle |
| :--- | :--- |
| R1 | **Un billet = un trajet.** Il est acheté à la montée : l'acheter, c'est être dans le bus. |
| R2 | La vente d'un billet n'est possible **que pendant le trajet** (entre heure de début et heure de fin). |
| R3 | **Un trajet ne s'annule jamais.** Cycle : `PLANIFIE → EN_COURS → TERMINE`. |
| R4 | **Panne en cours de route** : le trajet passe `INTERROMPU`, les passagers montent dans le **bus suivant de la même ligne avec leur billet** (transfert unique, tracé). |
| R5 | **Pas de blocage sur la capacité** : le passager est déjà à bord. La capacité sert d'**indicateur** (taux de remplissage, alerte de surcharge). |
| R6 | **Paiement en espèces uniquement.** Chaque encaissement est rattaché à l'agent, au trajet et à l'heure ; il est **immuable**. |
| R7 | Une erreur de vente se corrige par **annulation avec motif** (contre-écriture), jamais par suppression. |
| R8 | En fin de service, le receveur **verse ses espèces** au caissier : montant attendu (calculé) vs montant remis → **écart tracé et validé**. |
| R9 | Les **abonnements** se vendent **en agence uniquement**, par le caissier (vérification d'identité). |
| R10 | Le **POS du receveur fonctionne hors ligne** : vente et vérification sans réseau, synchronisation dès que possible. |

---

## 3. Concepts clés du modèle

| Concept | Définition |
| :--- | :--- |
| **Affectation (trajet)** | Un bus + un chauffeur + une ligne + une date + heure de début/fin. Statuts : `PLANIFIE`, `EN_COURS`, `TERMINE`, `INTERROMPU`. |
| **Billet** | Émis à bord par le receveur, valable **pendant son trajet** (et une fois sur le trajet suivant de la ligne si son trajet est interrompu). Passager optionnel (vente anonyme). Statuts : `VALIDE`, `ANNULE`. |
| **Titre de transport** | Abonnement nominatif vendu en agence, valable sur une période, prix issu de la `ConfigurationAbonnement` active. |
| **Validation** | Trace d'une montée : abonné scanné, billet transféré (R4). Base de la fréquentation. |
| **Paiement** | Encaissement espèces immuable : montant, agent, trajet (billet) ou agence (abonnement), horodatage, référence unique. |
| **Versement** | Remise d'espèces d'un receveur au caissier : période, montant attendu, montant remis, écart, validé par. |
| **Appareil (POS)** | Terminal enrôlé d'un receveur : identifiant, clé publique de signature, compteur de numérotation hors ligne. |
| **Capacité** | `capaciteAssise + capaciteDebout` du bus — indicateur uniquement (R5). |

---

## 4. Rôles et parcours cibles

| Rôle | Parcours MVP |
| :--- | :--- |
| **Contrôleur (receveur)** | Ouvre son service sur un trajet → vend des billets en espèces (hors ligne possible) → scanne les abonnements → accepte les billets transférés après panne → signale une panne → clôt son service et verse ses espèces. |
| **Caissier (agence)** | Crée/retrouve le compte passager (CNI) → vend ou renouvelle un abonnement en espèces → reçoit les versements des receveurs et valide les écarts → clôture sa propre caisse. |
| **Passager (app)** | Consulte les lignes et horaires → affiche le QR de son abonnement → consulte son historique. **N'achète rien dans l'app.** |
| **Chauffeur** | Consulte ses trajets du jour → démarre / termine un trajet → signale une panne. |
| **Agent d'exploitation** | Gère lignes, arrêts et trajets ; suit les trajets en cours et interrompus. |
| **Responsable de flotte** | Gère les véhicules et leur état. |
| **Admin** | RH, offres d'abonnement, enrôlement des appareils, rapports de recettes et d'écarts. |
| **Mécanicien** | Hors MVP. |

---

## 5. Phases

Légende taille : **S** ≈ 1–2 j · **M** ≈ 3–5 j · **L** ≈ 1–2 semaines (estimations indicatives, 1 dev backend).

### Phase 0 — Fondations

- [x] Sécurité par rôle (`@EnableMethodSecurity`, matrice d'accès dans `SecurityConfig`)
- [x] Appartenance des données (`AccesService` : un passager n'accède qu'à ses ressources)
- [x] Exceptions métier (`ResourceNotFoundException` 404, `BusinessException` 400) et handler global
- [x] Suppression du siège
- [x] Cohérence des trajets (horaires, chevauchements chauffeur/bus, bus indisponible)
- [x] `GET /api/trajets` (recherche apps, places restantes)
- [ ] **Enums** pour les statuts `String` (`Affectation.statut`, `Paiement.statut`, `Panne.gravite/etat`, `Maintenance.type`) — **M**
- [ ] **Montants en `Long`** (FCFA, pas de centimes) au lieu de `Double` — inclus ci-dessus
- [x] **Tests d'intégration** Testcontainers MySQL sur les flux critiques (29 tests : sécurité, vente à bord, contrôle/transfert, abonnements, trajets) — **M**
- [ ] Profils `dev` / `prod`, configuration CORS explicite — **S**

> Sans Flyway, le schéma reste géré par `ddl-auto=update` : toute suppression de colonne/table, changement de type ou de valeur d'enum est livré avec son **script SQL manuel**.

### Phase 1 — Billetterie « vente à bord » (refonte)

- [x] Statut de trajet enum `PLANIFIE → EN_COURS → TERMINE` + `INTERROMPU` (R3, R4) — **S**
- [x] Vente de billet **réservée au contrôleur**, uniquement pendant le trajet (R1, R2) — **S**
- [x] Billet émis directement `VALIDE` ; suppression de `RESERVE` et `UTILISE` — **S**
- [x] **Capacité en indicateur** : suppression du blocage de vente, taux de remplissage et alerte de surcharge (R5) — **S**
- [x] Scan d'un billet = **vérification non consommante** (appartient au trajet, trajet en cours) — **S**
- [x] **Transfert après panne** : billet d'un trajet `INTERROMPU` accepté une fois sur le trajet suivant de la même ligne (R4) — **M**
- [x] Entité **`Validation`** : montées d'abonnés et transferts de billets — **M**
- [x] Souscription d'abonnement **réservée au caissier** (R9) ; retrait du droit d'achat pour le rôle passager — **S**
- [x] Annulation d'un billet par contre-écriture avec motif (R7) — **S**

Livré avec un endpoint minimal d'interruption (`POST /api/trajets/{id}/interrompre`), prérequis du transfert. Le passage `PLANIFIE → EN_COURS → TERMINE` (démarrer / terminer) reste à faire en phase 4 ; la fenêtre de montée s'appuie pour l'instant sur les horaires.

### Phase 2 — Cash traçable

- [x] **Paiement immuable** : mode `ESPECES` (enum), agent encaisseur, trajet ou agence, horodatage ; aucune modification ni suppression (R6) — **M**
- [x] **Service du receveur** : ouverture sur un trajet / une journée, clôture — **S**
- [x] **Versement** (en fin de service) : montant attendu calculé, montant remis déclaré, écart, validation par le caissier (R8) — **M**
- [ ] Clôture de caisse du caissier d'agence (abonnements + versements reçus) — **S** *(partiel : ses abonnements apparaissent dans le rapport par agent ; récapitulatif des versements reçus à faire)*
- [x] Rapports : recettes du jour par agent et par ligne, billets annulés, écarts de caisse (par trajet : `GET /api/billets/trajet/{id}`) — **M**

### Phase 3 — Terrain hors ligne (R10)

- [x] **Enrôlement des appareils POS** : identifiant, clé publique Ed25519 générée sur l'appareil — **S**
- [x] **Numérotation hors ligne** des billets : `MLT-{codeAppareil}-{compteur}` (aucune collision possible) — **S**
- [x] **QR signé** : billets signés par la clé de l'appareil émetteur, abonnements signés par le serveur — **M**
- [x] **Synchronisation par lot** `POST /api/sync/ventes` et `/api/sync/validations`, **idempotente** (rejouable sans doublon) — **M**
- [x] Contrôle à la synchronisation : vente horodatée dans la fenêtre du trajet (avec tolérance), double usage, ventes orphelines — **M**
- [x] Données embarquées au démarrage du service : trajets du jour, clés publiques des appareils, abonnements suspendus — **S**

> **Règle hors ligne retenue** : le POS accepte en transfert un billet de la **même ligne, même jour**, émis sur un trajet antérieur **il y a moins de 90 min** (configurable), une seule fois. Le serveur contrôle a posteriori : trajet réellement interrompu, transfert unique, délai. Les écarts deviennent des **anomalies** auditables (rien n'est annulé, le passager a voyagé). Une vente signée est toujours enregistrée ; seules les données falsifiées sont rejetées.

### Phase 4 — Exploitation et administration

- [x] Chauffeur : `GET /api/chauffeur/trajets` (ses trajets du jour), démarrer / terminer — **M**
- [x] **Signalement de panne** (chauffeur ou receveur) → trajet `INTERROMPU` + véhicule `EN_PANNE` + `Panne` créée — **S**
- [x] `PUT` véhicule (dont son état) et `PUT` trajet, liste des trajets à réaffecter après panne — **S**
- [x] `GET /api/lignes/{id}` avec arrêts ordonnés + API CRUD des arrêts — **M**
- [x] Pagination des listes qui grossissent (trajets admin avec filtres, passagers, abonnements) — **S**
- [x] Suspension / réactivation d'un compte ou d'un abonnement (token d'un compte suspendu refusé immédiatement) — **S**

### Phase 5 — Pilotage

- [x] Tableau de bord `GET /api/rapports/tableau-de-bord` : recettes (et variation vs veille), trajets par statut et interrompus, fréquentation par ligne (billets, abonnés, transferts), taux de montées par ligne et trajets les plus chargés, caisse (services à verser, écarts), anomalies, flotte, tendance 7 jours — **M**
- [x] Export CSV des ventes, versements et validations (Excel FR, 92 jours max) — **S**

### Phase 6 — Mise en production du pilote

- [ ] **Flyway** : script `V1` depuis le schéma final, passage à `ddl-auto=validate` — **S**
- [ ] Dockerfile, healthcheck, déploiement Coolify, HTTPS — **S**
- [ ] **Secrets en variables d'environnement** (JWT, MySQL, clé de signature serveur) — **S**
- [ ] Restreindre Actuator (`management.endpoints.web.exposure.include=*` expose tout aujourd'hui) — **S**
- [ ] Sauvegarde MySQL quotidienne, logs structurés — **S**
- [ ] Limitation des tentatives sur `/api/auth/connexion` — **S**
- [ ] Désactiver `AdminInitializer` en prod — **S**

---

## 6. Ordre et dépendances

```text
Phase 0 (enums, tests)
   └─> Phase 1 (vente à bord) ─> Phase 2 (cash traçable) ─┐
                             └─> Phase 3 (hors ligne) ────┴─> Phase 4 (exploitation) ─> Phase 5 (pilotage) ─> Phase 6 (prod)
```

- Les **enums de la phase 0** et la **phase 1** se recoupent (statuts de trajet et de billet) : à traiter ensemble.
- Phases 2 et 3 parallélisables une fois la phase 1 posée.
- **Chemin critique : le hors ligne (phase 3)**, qui implique aussi un gros travail dans l'app contrôleur.
- Le signalement de panne (phase 4) est un prérequis fonctionnel du transfert (phase 1) : un endpoint minimal sera livré dès la phase 1.
- Estimation globale backend : **6 à 8 semaines** pour un dev seul (indicative).

---

## 7. Impact sur les clients

| Phase | Back-office Laravel | App usager | App contrôleur (POS) |
| :--- | :--- | :--- | :--- |
| 0 | Statuts envoyés en enum | — | — |
| 1 | Vente de billets retirée du guichet ; souscription d'abonnement en agence | Suppression de l'achat | Vente à bord, scan non consommant, transferts |
| 2 | Écrans versements, écarts, clôture | — | Ouverture / clôture de service, versement |
| 3 | Enrôlement des appareils | QR d'abonnement signé | Mode hors ligne complet, synchronisation |
| 4 | Pannes, arrêts, édition trajets / véhicules | Lignes et arrêts | Signalement de panne |
| 5 | Tableau de bord | — | — |

### Changements déjà livrés à répercuter

- `siegeId` retiré de la requête d'achat, `siegeNumero` retiré de la réponse billet
- Erreurs : 404 (introuvable), 400 (règle métier), 401 (login), 403 (droits) au lieu de 500
- Création de trajet : `heureDebut` et `heureFin` obligatoires
- Routes `GET/PUT/DELETE /api/auth/passagers/{id}` désormais protégées par token
- Scan billet : `POST /api/billets/controler/{numeroBillet}?affectationId=` — paramètre **obligatoire**
- Nouvelle route `GET /api/trajets` pour les apps (à utiliser à la place de `/api/admin/affectations`)
- **Phase 1** : `POST /api/billets/acheter` réservé au rôle CONTROLEUR, corps réduit à `{passagerId?, affectationId}` (espèces implicites)
- **Phase 1** : scan billet renvoie `ControleBilletResponseDto` `{transfert, message, billet}` et ne consomme plus le billet
- **Phase 1** : scan abonnement exige `?affectationId=` ; souscription réservée CAISSIER/ADMIN, corps réduit à `{passagerId}`
- **Phase 1** : statut de trajet en enum (`PLANIFIE`, `EN_COURS`, `TERMINE`, `INTERROMPU`), champ `statut` retiré de la création
- **Phase 1** : nouveaux endpoints `POST /api/billets/{id}/annuler`, `GET /api/billets/trajet/{id}`, `POST /api/trajets/{id}/interrompre`
- **Phase 2** : le receveur doit ouvrir son service (`POST /api/services-receveur/ouvrir`) avant de vendre, sinon 400
- **Phase 2** : nouveaux endpoints `/api/services-receveur` (en-cours, cloturer, versement, liste) et `/api/rapports` (recettes, ecarts)
- **Documentation** : guide d'intégration complet dans `docs/API.md` ; Swagger UI réparé (`/swagger-ui.html`)
- **Corrections** : `POST /api/auth/connexion` renvoie désormais `"type": "Bearer"` ; les réponses passager renseignent `role` ; `GET`/`DELETE /api/admin/vehicules/{id}` renvoient une erreur JSON standard en 404
- **Phase 5** : nouveaux endpoints `GET /api/rapports/tableau-de-bord` et `GET /api/rapports/exports/{ventes|versements|validations}.csv` (à afficher / proposer en téléchargement dans le back-office)
- **Phase 4** : réponses **paginées** (`{contenu, page, taille, totalElements, totalPages}`) pour `GET /api/admin/affectations`, `GET /api/auth/passagers`, `GET /api/titres-transport`
- **Phase 4** : nouveaux endpoints `/api/chauffeur/trajets`, `/api/trajets/{id}/demarrer|terminer`, `PUT /api/admin/affectations/{id}`, `/a-reaffecter`, `PUT`/`PATCH` véhicules, `/api/lignes`, arrêts, suspensions
- **Phase 3** : `BilletResponseDto` expose `qrCode` (signé) et `horsLigne` ; nouveaux endpoints `/api/admin/appareils`, `/api/sync/*`, `GET /api/titres-transport/{code}/qr`, `GET /api/rapports/anomalies`

---

## 8. Décisions

### Prises

| Sujet | Décision |
| :--- | :--- |
| Paiement | Espèces uniquement, traçabilité complète ; mobile money en v1.1 |
| Billet | Un billet par trajet, acheté à la montée |
| Vendeur à bord | Le contrôleur joue le rôle de receveur |
| Abonnements | Vendus en agence par le caissier |
| Annulation de trajet | Impossible |
| Panne en route | Passagers transférés sur le bus suivant avec leur billet |
| Capacité | Indicateur, pas de blocage |
| Hors ligne | Obligatoire dès le MVP (vente et vérification) |
| Flyway | Reporté à la mise en production |
| Versements | En fin de service du receveur |
| Transfert hors ligne | Délai maximal de 90 min après l'émission du billet (configurable) ; contrôle a posteriori et anomalies |

### Restant à prendre

1. **Périmètre du pilote** : nombre de lignes et de bus.
