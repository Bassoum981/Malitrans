# Roadmap MVP — MaliTrans Backend

> Dernière mise à jour : 2026-11-27 — branche `evolution/backend-securite`

## 1. Objectif du MVP

Exploiter **1 à 2 lignes pilotes à Bamako** de bout en bout :

- l'**admin** planifie les trajets (bus + chauffeur + ligne + horaire) ;
- le **passager** achète son billet ou son abonnement dans l'app, ou au guichet ;
- le **contrôleur** valide à bord, même avec un réseau instable ;
- l'**admin** voit les ventes et la fréquentation du jour.

### Hors périmètre MVP

- Maintenance complète (parcours mécanicien, historique, coûts)
- Suivi GPS temps réel des bus
- Recherche d'itinéraire multi-lignes avec correspondances
- Notifications push, fidélité, multi-langue

---

## 2. Concepts clés du modèle

| Concept | Définition |
| :--- | :--- |
| **Affectation** | **Un trajet** : un bus + un chauffeur + une ligne + une date + heure de début/fin. C'est le « départ » sur lequel on vend un billet. |
| **Billet** | Titre ponctuel lié à **un trajet**. Passager optionnel (vente anonyme au guichet/à bord). `VALIDE → UTILISE` au scan. |
| **Titre de transport** | Abonnement lié à un passager, valable sur une période, prix issu de la `ConfigurationAbonnement` active. |
| **Capacité** | `capaciteAssise + capaciteDebout` du bus ; placement libre, pas de siège. |

---

## 3. État des lieux des parcours

| Acteur | Parcours principal | Niveau actuel | Manques principaux |
| :--- | :--- | :--- | :--- |
| Passager | Inscription → trajet → achat → QR | Fonctionnel | Pas de filtre trajets (ligne/date), pas d'API arrêts, paiement simulé, pas d'annulation |
| Caissier | Vente billets / abonnements | Fonctionnel | Paiement non rattaché au caissier, pas de clôture de caisse |
| Contrôleur | Scan billet / abonnement, vente à bord | Fonctionnel | Billet d'un autre trajet accepté, montées abonnés non tracées, pas de mode hors ligne |
| Admin | RH, flotte, lignes, trajets, offres | Partiel | Pas de `PUT` véhicule / trajet, pas de reporting, pas de suspension de compte |
| Responsable flotte | Gestion véhicules | Minimal | Impossible de changer l'état d'un véhicule |
| Agent d'exploitation | Gestion lignes et trajets | Minimal | — |
| Chauffeur | — | Inexistant | Pas de consultation de ses trajets |
| Mécanicien | — | Inexistant | Domaine maintenance sans API |

---

## 4. Phases

Légende taille : **S** ≈ 1–2 j · **M** ≈ 3–5 j · **L** ≈ 1–2 semaines (estimations indicatives, 1 dev backend).

### Phase 0 — Fondations

- [x] Sécurité par rôle (`@EnableMethodSecurity`, matrice d'accès dans `SecurityConfig`)
- [x] Appartenance des données (`AccesService` : un passager n'accède qu'à ses ressources)
- [x] Exceptions métier (`ResourceNotFoundException` 404, `BusinessException` 400) et handler global
- [x] Suppression du siège, contrôle de capacité avec verrou pessimiste
- [x] Cohérence des trajets (horaires, chevauchements chauffeur/bus, bus indisponible, vente sur trajet terminé)
- [ ] **Enums** pour les statuts `String` (`Affectation.statut`, `Paiement.statut`, `Panne.gravite/etat`, `Maintenance.type`) — **M**
- [ ] **Montants en `Long`** (FCFA, pas de centimes) au lieu de `Double` — inclus ci-dessus
- [ ] **Tests d'intégration** Testcontainers MySQL : achat, capacité, contrôle, droits d'accès — **M**
- [ ] Profils `dev` / `prod`, configuration CORS explicite — **S**

**Livrable** : filet de tests sur les flux critiques.

> Sans Flyway, le schéma reste géré par `ddl-auto=update` : toute suppression de colonne/table ou changement de type (ex. statut `String` → enum) nécessite un script SQL manuel fourni avec le changement.

### Phase 1 — Compléter les parcours cœur

**Passager — trouver son trajet**
- [x] `GET /api/trajets?ligneId=&date=&aVenir=true` (route de lecture apps, hors `/api/admin`, avec places restantes) — **S**
- [ ] `GET /api/lignes/{id}` avec arrêts ordonnés + API CRUD des arrêts (admin) — **M**
- [ ] Pagination de toutes les listes — **S**

**Contrôleur — contrôler le bon trajet**
- [x] Le scan reçoit l'`affectationId` du bus du contrôleur ; refus d'un billet d'un autre trajet — **S**
- [ ] Entité **`Validation`** (qui, quoi, quel trajet, quand) pour billets **et** abonnés — **M**

**Exploitation — cycle de vie d'un trajet**
- [ ] Statut enum `PLANIFIE → EN_COURS → TERMINE` / `ANNULE` — **S**
- [ ] Chauffeur : `GET /api/chauffeur/trajets` (ses trajets du jour), démarrer / terminer un trajet — **M**
- [ ] Annulation d'un trajet → annulation de ses billets — **S**

**Admin — compléter le CRUD**
- [ ] `PUT` véhicule (dont son **état**) et `PUT` trajet — **S**
- [ ] Signalement d'une panne → véhicule `EN_PANNE` (maintenance minimale) — **S**
- [ ] Suspension / réactivation d'un compte ou d'un abonnement — **S**
- [ ] Endpoint d'annulation de billet (caissier / admin, avant le départ uniquement) — **S**

### Phase 2 — Paiement et caisse

- [ ] Cycle `EN_ATTENTE → REUSSI / ECHOUE` ; billet `RESERVE → VALIDE` — **M**
- [ ] Expiration automatique des réservations non payées (`@Scheduled`) → libère la capacité — **S**
- [ ] **Espèces au guichet** : validation immédiate, paiement rattaché au caissier — **S**
- [ ] **Mobile money** via agrégateur : webhook signé, idempotence, rapprochement — **L**
- [ ] Clôture de caisse : total du jour par caissier et par mode de paiement — **S**

### Phase 3 — Sécurité du QR et terrain

- [ ] **QR signé** (Ed25519 côté serveur) pour billets et titres, durée de validité courte pour les abonnements — **M**
- [ ] **Vérification hors ligne** dans l'app contrôleur avec la clé publique — **M** (côté app)
- [ ] **Synchronisation** `POST /api/validations/sync` des montées hors ligne, détection de double usage — **M**
- [ ] Distribution de la clé publique et de la liste des titres suspendus au démarrage de l'app — **S**

### Phase 4 — Pilotage

- [ ] Tableau de bord admin : ventes/jour/ligne, CA par mode de paiement, taux de remplissage par trajet, fréquentation abonnés — **M**
- [ ] Export CSV des ventes et des validations — **S**

### Phase 5 — Mise en production du pilote

- [ ] **Flyway** (reporté depuis la phase 0) : script `V1` depuis le schéma final, passage à `ddl-auto=validate` — **S**
- [ ] Dockerfile, healthcheck, déploiement Coolify, HTTPS — **S**
- [ ] **Secrets en variables d'environnement** (JWT, MySQL, clé de signature QR, clés agrégateur) — **S**
- [ ] Restreindre Actuator (`management.endpoints.web.exposure.include=*` expose tout aujourd'hui) — **S**
- [ ] Sauvegarde MySQL quotidienne, logs structurés — **S**
- [ ] Limitation des tentatives sur `/api/auth/connexion` — **S**
- [ ] Désactiver `AdminInitializer` en prod — **S**

---

## 5. Ordre et dépendances

```text
Phase 0 (enums, tests)
   └─> Phase 1 (parcours) ──┬─> Phase 2 (paiement) ──┐
                            └─> Phase 3 (QR offline) ─┴─> Phase 4 (pilotage) ─> Phase 5 (prod + Flyway)
```

- **Flyway reporté à la mise en prod** : en développement, `ddl-auto=update` + SQL manuel quand nécessaire.
- Phases 2 et 3 parallélisables.
- **Chemin critique : le mobile money.** Contrat agrégateur et accès sandbox = délais externes, à lancer dès maintenant.
- Estimation globale backend : **6 à 9 semaines** pour un dev seul (dépend surtout du mobile money et du temps passé sur les apps).

---

## 6. Impact sur les clients

| Phase | Back-office Laravel | App usager | App contrôleur |
| :--- | :--- | :--- | :--- |
| 0 | Statuts envoyés en enum | — | — |
| 1 | Écrans trajets, arrêts, pannes, annulation | Recherche de trajets | Envoi de l'`affectationId` au scan |
| 2 | Caisse, clôture | Paiement asynchrone | — |
| 3 | — | Affichage du QR signé | Vérification hors ligne + synchronisation |
| 4 | Tableau de bord | — | — |

### Changements déjà livrés à répercuter

- `siegeId` retiré de la requête d'achat, `siegeNumero` retiré de la réponse billet
- Erreurs : 404 (introuvable), 400 (règle métier, ex. « bus complet », « trajet terminé »), 401 (login), 403 (droits) au lieu de 500
- Création de trajet : `heureDebut` et `heureFin` obligatoires
- Routes `GET/PUT/DELETE /api/auth/passagers/{id}` désormais protégées par token
- Scan billet : `POST /api/billets/controler/{numeroBillet}?affectationId=` — paramètre **obligatoire** (400 sinon)
- Nouvelle route `GET /api/trajets` pour les apps (à utiliser à la place de `/api/admin/affectations`)

---

## 7. Décisions à prendre

1. **Paiement au lancement** : espèces seules (guichet + à bord) et mobile money en v1.1, ou mobile money dès le pilote ? Si oui, quel agrégateur ?
2. **Contrôle hors ligne obligatoire pour le MVP ?** (recommandé vu le réseau à bord, mais ajoute la phase 3 au chemin critique)
3. **Périmètre du pilote** : nombre de lignes et de bus.
4. **Trajet annulé** : remboursement, avoir ou report sur le trajet suivant ?
