# MaliTrans — Guide d'intégration de l'API

> Référence pour les équipes **Back-office Laravel**, **App usager** (`mali_trans_app`) et **App contrôleur / chauffeur** (`malitrans_controleur_app`).
> Tous les endpoints décrits ici sont **couverts par les tests d'intégration** (96/96) et les exemples JSON proviennent de réponses **réelles** capturées pendant ces tests.

## Sommaire

1. [Démarrage rapide](#1-démarrage-rapide)
2. [Conventions communes](#2-conventions-communes)
3. [Rôles et applications](#3-rôles-et-applications)
4. [Parcours par application](#4-parcours-par-application)
5. [Référence des endpoints](#5-référence-des-endpoints)
   - [5.1 Authentification et comptes](#51-authentification-et-comptes)
   - [5.2 Employés (admin)](#52-employés-admin)
   - [5.3 Réseau : lignes et arrêts](#53-réseau--lignes-et-arrêts)
   - [5.4 Flotte : véhicules](#54-flotte--véhicules)
   - [5.5 Trajets (affectations)](#55-trajets-affectations)
   - [5.6 Billets](#56-billets)
   - [5.7 Abonnements](#57-abonnements)
   - [5.8 Services receveur et versements](#58-services-receveur-et-versements)
   - [5.9 Terminaux POS et synchronisation hors ligne](#59-terminaux-pos-et-synchronisation-hors-ligne)
   - [5.10 Rapports, tableau de bord et exports](#510-rapports-tableau-de-bord-et-exports)
6. [QR codes signés (format MT1)](#6-qr-codes-signés-format-mt1)
7. [Mode hors ligne du POS](#7-mode-hors-ligne-du-pos)
8. [Énumérations](#8-énumérations)
9. [Maintenir cette documentation](#9-maintenir-cette-documentation)

---

## 1. Démarrage rapide

| Élément | Valeur |
| :--- | :--- |
| URL de base (dev) | `http://localhost:8080` |
| Swagger UI | `http://localhost:8080/swagger-ui.html` (bouton **Authorize** → coller le token) |
| Spécification OpenAPI | `GET /v3/api-docs` (JSON, importable dans Postman / Insomnia / générateurs de clients) |
| Format | JSON UTF-8 (sauf exports CSV) |
| Authentification | `Authorization: Bearer <token>` sur toutes les routes sauf connexion et inscription |
| Durée du token | 24 h |
| Compte admin de dev | `admin@malitrans.ml` / `Admin123!` (créé au démarrage) |

```bash
# 1. Se connecter
curl -s -X POST http://localhost:8080/api/auth/connexion \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@malitrans.ml","motDePasse":"Admin123!"}'

# 2. Appeler une route protégée avec le token reçu
curl -s http://localhost:8080/api/lignes -H "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9..."
```

---

## 2. Conventions communes

### 2.1 Formats

| Type | Format | Exemple |
| :--- | :--- | :--- |
| Date | `yyyy-MM-dd` | `"2030-01-15"` |
| Heure (requête) | `HH:mm` ou `HH:mm:ss` | `"10:00"` |
| Heure (réponse) | `HH:mm:ss` | `"10:00:00"` |
| Date-heure | `yyyy-MM-ddTHH:mm:ss`, **heure locale de Bamako (UTC), sans fuseau** | `"2030-01-15T10:20:00"` |
| Montant | nombre en **FCFA**, sans centimes (envoyé/renvoyé en décimal) | `300.0` |
| Identifiants | entiers (`id`) ou codes métier (`numeroBillet`, `codeTitre`, `code` d'appareil) | `42`, `"MLT-P01-17"` |

Les champs inconnus envoyés dans une requête sont **ignorés** (pas d'erreur).

### 2.2 Codes HTTP

| Code | Signification | Que faire côté client |
| :--- | :--- | :--- |
| `200` | Succès | — |
| `201` | Ressource créée | — |
| `204` | Succès sans contenu (suppression) | — |
| `400` | Règle métier violée, validation ou requête mal formée | Afficher `message` (et `validationErrors` sur un formulaire) |
| `401` | Identifiants de connexion incorrects | Afficher « Email ou mot de passe incorrect » |
| `403` | Token absent/invalide/expiré, **compte suspendu**, ou rôle insuffisant | Si token expiré : renvoyer vers la connexion |
| `404` | Ressource introuvable | Afficher `message` |
| `500` | Erreur inattendue (journalisée côté serveur) | Message générique, réessayer |

> ⚠️ Une requête **sans token** reçoit `403` (et non `401`). Un `401` n'apparaît que sur `POST /api/auth/connexion`.

### 2.3 Format des erreurs

Toutes les erreurs ont le même corps JSON :

```json
{
  "timestamp": "2026-11-27T04:21:51.099295",
  "status": 400,
  "error": "Règle métier non respectée",
  "message": "Ce trajet est terminé : montée impossible.",
  "validationErrors": null
}
```

Erreur de validation de formulaire (`validationErrors` = champ → message) :

```json
{
  "status": 400,
  "error": "Erreur de validation",
  "message": "Certains champs sont invalides",
  "validationErrors": {
    "dureeJours": "La durée doit être supérieure à 0",
    "prix": "Le prix doit être supérieur à 0",
    "libelle": "Le libellé est obligatoire"
  }
}
```

Les messages sont **en français et destinés à l'utilisateur final** : ils peuvent être affichés tels quels.

### 2.4 Pagination

Trois listes sont paginées : `GET /api/admin/affectations`, `GET /api/auth/passagers`, `GET /api/titres-transport`.

| Paramètre | Défaut | Contrainte |
| :--- | :--- | :--- |
| `page` | `0` | ≥ 0 |
| `taille` | `20` | 1 à 100 |

```json
{
  "contenu": [ ... ],
  "page": 0,
  "taille": 20,
  "totalElements": 5,
  "totalPages": 1
}
```

Les autres listes renvoient directement un tableau JSON `[ ... ]`.

---

## 3. Rôles et applications

| Rôle (`role`) | Application | Usage principal |
| :--- | :--- | :--- |
| `ROLE_ADMIN` | Back-office Laravel | Tout : RH, réseau, flotte, offres, appareils, suspensions, rapports |
| `AGENT_EXPLOITATION` | Back-office Laravel | Lignes, arrêts, trajets, réaffectation |
| `RESPONSABLE_FLOTTE` | Back-office Laravel | Véhicules et leur état |
| `ROLE_CAISSIER` | Back-office Laravel (guichet / agence) | Abonnements, versements des receveurs, annulations, recettes du jour |
| `ROLE_CONTROLEUR` | App contrôleur (POS) | **Receveur** : vente à bord en espèces, scans, synchronisation |
| `ROLE_CHAUFFEUR` | App contrôleur / chauffeur | Ses trajets du jour, démarrer / terminer, signaler une panne |
| `ROLE_PASSAGER` | App usager | Consultation (lignes, horaires), QR d'abonnement, historique — **aucun achat** |
| `ROLE_MECANICIEN` | — | Hors MVP (compte gérable, aucune route dédiée) |

Règles métier structurantes (détail : `roadmap.md` §2) :

- **Paiement en espèces uniquement.** Le billet est **acheté à la montée** auprès du receveur, pour **un trajet**.
- Un trajet **ne s'annule jamais** ; en cas de panne il passe `INTERROMPU` et ses billets sont acceptés **une fois** sur le trajet suivant de la même ligne.
- La **capacité** du bus est un **indicateur** : elle ne bloque jamais une vente.
- Les **abonnements** se vendent **en agence**, par le caissier.
- Le receveur **ouvre un service** avant de vendre et **verse ses espèces** au caissier en fin de service.

---

## 4. Parcours par application

### 4.1 Back-office Laravel — Administration

```text
Connexion (admin)
 ├─ RH : CRUD employés ............................ /api/admin/employes/{type}
 ├─ Réseau : lignes + arrêts ...................... /api/admin/lignes, /api/admin/arrets
 ├─ Flotte : véhicules + état ..................... /api/admin/vehicules
 ├─ Planification : trajets ....................... /api/admin/affectations (paginé, filtres date/ligne)
 │    └─ Après une panne : /api/admin/affectations/a-reaffecter → PUT /api/admin/affectations/{id}
 ├─ Offres d'abonnement ........................... /api/configurations-abonnement
 ├─ Terminaux POS : enrôlement / révocation ....... /api/admin/appareils
 ├─ Suspensions : comptes / abonnements ........... /api/admin/utilisateurs/{id}/suspendre, /api/titres-transport/{code}/suspendre
 └─ Pilotage : tableau de bord, écarts, anomalies, exports CSV ... /api/rapports/*
```

### 4.2 Back-office Laravel — Caissier d'agence

```text
Connexion (caissier)
 ├─ Vendre un abonnement : (créer le compte passager si besoin) → POST /api/titres-transport/souscrire
 ├─ Recevoir un versement :
 │    GET /api/services-receveur?statut=CLOTURE         (services en attente)
 │    POST /api/services-receveur/{id}/versement         (montant compté ; commentaire si écart)
 ├─ Corriger une erreur de vente : POST /api/billets/{id}/annuler (motif obligatoire)
 └─ Recettes du jour : GET /api/rapports/recettes?date=
```

### 4.3 App contrôleur (POS) — Journée du receveur

```text
1. Connexion (contrôleur)                               POST /api/auth/connexion
2. Charger les données du jour (hors ligne ensuite)     GET  /api/sync/donnees-embarquees?appareilCode=P01
3. Ouvrir son service                                   POST /api/services-receveur/ouvrir
4. Choisir le trajet de son bus                         (liste issue de l'étape 2, ou GET /api/trajets?ligneId=)
5. Pendant le trajet :
   - Vendre un billet : en ligne  → POST /api/billets/acheter
                        hors ligne → générer + signer le QR localement (§6, §7), imprimer
   - Scanner un abonnement : en ligne → POST /api/titres-transport/controler/{code}?affectationId=
                             hors ligne → vérifier la signature localement, mettre en file
   - Scanner un billet (transfert après panne) : en ligne → POST /api/billets/controler/{numero}?affectationId=
   - Panne : POST /api/trajets/{id}/interrompre
6. Dès que le réseau revient : POST /api/sync/ventes puis POST /api/sync/validations
7. Fin de service : synchroniser, puis POST /api/services-receveur/{id}/cloturer
8. Remettre les espèces au caissier (versement saisi par le caissier)
```

> **Important** : synchroniser **avant** de clôturer le service. Une vente synchronisée après le versement est enregistrée mais signalée en anomalie `VENTE_SANS_SERVICE`.

### 4.4 App chauffeur

```text
GET  /api/chauffeur/trajets?date=          ses trajets du jour
POST /api/trajets/{id}/demarrer            dès 15 min avant le départ
POST /api/trajets/{id}/terminer
POST /api/trajets/{id}/interrompre         panne en route
```

### 4.5 App usager (passager)

```text
POST /api/auth/passagers/inscription       création de compte (publique)
POST /api/auth/connexion
GET  /api/lignes  →  GET /api/lignes/{id}  réseau et arrêts
GET  /api/trajets?ligneId=&date=           horaires et affluence (placesRestantes, surcharge)
GET  /api/titres-transport/passager/{id}   ses abonnements
GET  /api/titres-transport/{code}/qr       QR signé à afficher (à rafraîchir avant expireLe)
GET  /api/billets/passager/{id}            historique de ses billets (s'il a présenté son compte à l'achat)
GET/PUT/DELETE /api/auth/passagers/{id}    son propre compte
```

---

## 5. Référence des endpoints

Légende des rôles : **ADM** admin · **EXP** agent d'exploitation · **FLT** responsable de flotte · **CAI** caissier · **CTR** contrôleur/receveur · **CHF** chauffeur · **PAS** passager · **Auth** = tout utilisateur connecté · **Public** = sans token.

### 5.1 Authentification et comptes

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| POST | `/api/auth/connexion` | Public | `200` token |
| POST | `/api/auth/passagers/inscription` | Public | `201` passager |
| GET | `/api/auth/passagers?page=&taille=` | ADM | `200` page de passagers |
| GET | `/api/auth/passagers/{id}` | PAS (lui-même), ADM | `200` passager |
| PUT | `/api/auth/passagers/{id}` | PAS (lui-même), ADM | `200` passager |
| DELETE | `/api/auth/passagers/{id}` | PAS (lui-même), ADM | `204` |
| POST | `/api/admin/utilisateurs/{id}/suspendre` | ADM | `200` statut du compte |
| POST | `/api/admin/utilisateurs/{id}/reactiver` | ADM | `200` statut du compte |

**Connexion** — `POST /api/auth/connexion`

```json
{ "email": "passager129@test.ml", "motDePasse": "Secret123!" }
```

```json
{
  "id": 53,
  "type": "Bearer",
  "email": "passager129@test.ml",
  "nomComplet": "Passager129 Test",
  "role": "ROLE_PASSAGER",
  "statut": "ACTIF",
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOi..."
}
```

Utiliser `role` pour orienter l'utilisateur vers le bon écran. Erreurs : `401` identifiants faux · `403` compte suspendu ou inactif.

**Inscription / modification d'un passager** — corps :

| Champ | Type | Obligatoire | Règle |
| :--- | :--- | :---: | :--- |
| `email` | string | ✔ | format email, unique |
| `motDePasse` | string | ✔ | ≥ 6 caractères |
| `nom`, `prenom`, `telephone` | string | ✔ | |
| `adresse` | string | | |

Réponse passager :

```json
{ "id": 52, "email": "nouveau@test.ml", "nom": "Traoré", "prenom": "Awa", "telephone": "+22370000001",
  "adresse": null, "cni": null, "role": "ROLE_PASSAGER", "statut": "ACTIF" }
```

Le rôle est toujours forcé à `ROLE_PASSAGER`. Erreur `400` : « Cet email est déjà utilisé par un autre compte. »

**Suspension d'un compte** — effet **immédiat** : connexion refusée **et** tokens en cours rejetés (`403`). Un admin ne peut pas se suspendre lui-même.

```json
{ "id": 69, "email": "controleur154@test.ml", "nomComplet": "Controleur154 Test", "role": "ROLE_CONTROLEUR", "statut": "SUSPENDU" }
```

### 5.2 Employés (admin)

Six types, même structure : `/api/admin/employes/{type}` avec `{type}` ∈ `chauffeurs`, `caissiers`, `mecaniciens`, `responsables-flotte`, `agents-exploitation`, `controleurs`. Rôle : **ADM** uniquement.

| Méthode | Route | Réponse |
| :--- | :--- | :--- |
| POST | `/api/admin/employes/{type}` | `201` employé |
| GET | `/api/admin/employes/{type}` | `200` liste |
| GET | `/api/admin/employes/{type}/{id}` | `200` employé · `404` |
| PUT | `/api/admin/employes/{type}/{id}` | `200` employé |
| DELETE | `/api/admin/employes/{type}/{id}` | `204` |

**Champs communs** (requête) :

| Champ | Obligatoire | Remarque |
| :--- | :---: | :--- |
| `nom`, `prenom`, `email`, `telephone` | ✔ | email unique tous comptes confondus |
| `motDePasse` | ✔ création | ≥ 6 caractères. **Facultatif en modification (PUT)** : absent ou vide, le mot de passe actuel est conservé |
| `matricule` | ✔ (sauf contrôleurs) | |
| `dateEmbauche`, `service` | | `dateEmbauche` au format date |
| `salaire` | ✔ chauffeurs, caissiers, mécaniciens | > 0 |

**Champs spécifiques** :

| Type | Champs |
| :--- | :--- |
| `chauffeurs` | `numeroPermis` ✔ (unique), `categoriePermis` ✔, `dateExpirationPermis` ✔, `dateVisiteMedicale` |
| `caissiers` | `caisseId` ✔ (unique), `zone` ✔ |
| `mecaniciens` | `specialite` ✔ |
| `responsables-flotte` | `grade` |
| `agents-exploitation` | `zone` |
| `controleurs` | `zone` ✔, `photo`, `matricule` (facultatif) |

Exemple — création d'un chauffeur :

```json
{
  "nom": "Diarra", "prenom": "Awa", "email": "awa.diarra@malitrans.ml", "telephone": "+22376000000",
  "motDePasse": "Secret123!", "matricule": "CHF-001", "dateEmbauche": "2029-06-01", "service": "Exploitation",
  "salaire": 150000, "numeroPermis": "PERM-001", "categoriePermis": "D", "dateExpirationPermis": "2032-01-01"
}
```

```json
{
  "id": 87, "nom": "Diarra", "prenom": "Awa", "email": "awa.diarra@malitrans.ml", "telephone": "+22376000000",
  "matricule": "CHF-001", "dateEmbauche": "2029-06-01", "service": "Exploitation", "salaire": 150000.0,
  "numeroPermis": "PERM-001", "categoriePermis": "D", "dateExpirationPermis": "2032-01-01",
  "dateVisiteMedicale": null, "role": "ROLE_CHAUFFEUR", "statut": "ACTIF"
}
```

Les réponses reprennent les champs de la requête (sans mot de passe), plus `id`, `role` et `statut`.

### 5.3 Réseau : lignes et arrêts

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| GET | `/api/lignes` | Auth | `200` liste des lignes |
| GET | `/api/lignes/{id}` | Auth | `200` ligne + arrêts ordonnés |
| GET | `/api/admin/lignes` | Auth | `200` liste des lignes |
| POST | `/api/admin/lignes` | ADM, EXP | **`200`** ligne créée |
| PUT | `/api/admin/lignes/{id}` | ADM, EXP | `200` ligne |
| DELETE | `/api/admin/lignes/{id}` | ADM, EXP | `204` · `400` si des trajets y sont rattachés |
| POST | `/api/admin/lignes/{id}/arrets` | ADM, EXP | `201` arrêt |
| PUT | `/api/admin/arrets/{id}` | ADM, EXP | `200` arrêt |
| DELETE | `/api/admin/arrets/{id}` | ADM, EXP | `204` |

> `POST /api/admin/lignes` répond `200` (et non `201`) : comportement historique conservé pour le back-office.

**Ligne** (requête) : `numero` ✔ (unique, insensible à la casse), `nom` ✔, `couleur`, `distance` (km), `tarif` (FCFA).

```json
{ "id": 20, "numero": "L-99", "nom": "Kalaban - Centre", "couleur": "#1F6FEB", "distance": 12.5, "tarif": 250.0, "nombreArrets": 0 }
```

**Arrêt** (requête) : `nom` ✔, `ordre` ✔ (≥ 1, **unique par ligne**), `quartier`, `commune`, `latitude` (−90..90), `longitude` (−180..180).

`GET /api/lignes/{id}` :

```json
{
  "id": 1, "numero": "L-3", "nom": "Ligne 3", "couleur": null, "distance": null, "tarif": 300.0,
  "arrets": [
    { "id": 2, "ligneId": 1, "nom": "Marché", "quartier": "Badalabougou", "commune": "Commune V", "latitude": 12.62, "longitude": -7.99, "ordre": 1 },
    { "id": 1, "ligneId": 1, "nom": "Terminus Sud", "quartier": "Badalabougou", "commune": "Commune V", "latitude": 12.62, "longitude": -7.99, "ordre": 3 }
  ]
}
```

### 5.4 Flotte : véhicules

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| GET | `/api/admin/vehicules` | ADM, FLT, EXP | `200` liste |
| GET | `/api/admin/vehicules/{id}` | ADM, FLT, EXP | `200` · `404` |
| POST | `/api/admin/vehicules` | ADM, FLT | `201` |
| PUT | `/api/admin/vehicules/{id}` | ADM, FLT | `200` |
| PATCH | `/api/admin/vehicules/{id}/etat` | ADM, FLT | `200` |
| DELETE | `/api/admin/vehicules/{id}` | ADM, FLT | `204` · `404` |

**Véhicule** (requête POST/PUT) :

| Champ | Obligatoire (PUT) | Remarque |
| :--- | :---: | :--- |
| `immatriculation` | ✔ | unique |
| `capaciteAssise`, `capaciteDebout` | ✔ | ≥ 0 — servent à l'indicateur d'affluence |
| `etat` | ✔ | `EN_SERVICE`, `EN_PANNE`, `EN_MAINTENANCE`, `AU_DEPOT` |
| `numeroBus`, `marque`, `modele`, `annee`, `kilometrage`, `carburant`, `gpsActif` | | |

```json
{ "id": 25, "numeroBus": "B-12", "immatriculation": "BKO-1212-ML", "marque": "Tata", "modele": "LP 909", "annee": 2024,
  "capaciteAssise": 32, "capaciteDebout": 28, "kilometrage": null, "carburant": null, "etat": "EN_SERVICE",
  "gpsActif": true, "depot": null }
```

**Changer l'état** — `PATCH /api/admin/vehicules/{id}/etat` : `{ "etat": "EN_SERVICE" }`.
Un véhicule `EN_PANNE` ou `EN_MAINTENANCE` ne peut pas être affecté à un trajet.

### 5.5 Trajets (affectations)

Un **trajet** (affectation) = un bus + un chauffeur + une ligne + une date + une heure de début et de fin. Statuts : `PLANIFIE → EN_COURS → TERMINE`, ou `INTERROMPU` (panne).

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| GET | `/api/trajets?ligneId=&date=&aVenir=` | Auth | `200` liste (vue apps) |
| GET | `/api/chauffeur/trajets?date=` | CHF | `200` ses trajets |
| POST | `/api/trajets/{id}/demarrer` | CHF (les siens), EXP, ADM | `200` trajet `EN_COURS` |
| POST | `/api/trajets/{id}/terminer` | CHF (les siens), EXP, ADM | `200` trajet `TERMINE` |
| POST | `/api/trajets/{id}/interrompre` | CTR, CHF (les siens), EXP, ADM | `200` trajet `INTERROMPU` |
| GET | `/api/admin/affectations?date=&ligneId=&page=&taille=` | Auth | `200` page (vue admin) |
| POST | `/api/admin/affectations` | ADM, EXP | `201` |
| PUT | `/api/admin/affectations/{id}` | ADM, EXP | `200` |
| DELETE | `/api/admin/affectations/{id}` | ADM, EXP | `204` |
| GET | `/api/admin/affectations/a-reaffecter` | ADM, EXP, FLT | `200` liste |

**Vue apps** — `GET /api/trajets` (sans données du chauffeur). Paramètres : `ligneId` (optionnel), `date` (défaut : aujourd'hui), `aVenir` (défaut `true` : exclut les trajets terminés).

```json
[{
  "id": 11, "date": "2030-01-15", "heureDebut": "09:30:00", "heureFin": "10:30:00", "statut": "PLANIFIE",
  "ligneId": 12, "ligneNumero": "L-80", "ligneNom": "Ligne 80", "tarif": 300.0,
  "numeroBus": "BUS-87", "immatriculation": "AA-87-ML",
  "capaciteTotale": 50, "billetsVendus": 0, "monteesControlees": 0, "placesRestantes": 50, "surcharge": false
}]
```

`billetsVendus` + `monteesControlees` (abonnés, transferts) = montées. `placesRestantes` et `surcharge` sont **indicatifs** (affluence).

**Créer / modifier un trajet** — corps :

```json
{ "date": "2030-01-15", "heureDebut": "08:00", "heureFin": "09:00", "chauffeurId": 45, "vehiculeId": 19, "ligneId": 15 }
```

Tous les champs sont obligatoires. Le statut est toujours `PLANIFIE` à la création. Réponse (vue admin) :

```json
{ "id": 14, "date": "2030-01-15", "heureDebut": "08:00:00", "heureFin": "09:00:00", "statut": "PLANIFIE", "interrompuLe": null,
  "chauffeurId": 45, "nomCompletChauffeur": "Moussa Keita", "vehiculeId": 19, "numeroBusVehicule": "BUS-111",
  "immatriculationVehicule": "AA-111-ML", "ligneId": 15, "numeroLigne": "L-112", "nomLigne": "Ligne 112" }
```

Erreurs `400` :

| Message | Cause |
| :--- | :--- |
| L'heure de fin du trajet doit être postérieure à l'heure de début. | horaires incohérents |
| Ce chauffeur est déjà affecté à un trajet sur ce créneau. | chevauchement chauffeur |
| Ce véhicule est déjà affecté à un trajet sur ce créneau. | chevauchement bus |
| Le véhicule … est indisponible (EN_PANNE). | bus en panne / maintenance |
| Seul un trajet planifié peut être modifié (statut actuel : …). | PUT sur un trajet commencé |
| Impossible de modifier ce trajet : des billets ont déjà été vendus. | PUT après vente |
| Impossible de supprimer ce trajet : des billets ont déjà été vendus. | DELETE après vente |

**Démarrer** : possible dès **15 min avant** l'heure de départ (tolérance configurable). **Interrompre** (corps `{ "description": "Panne moteur" }`, obligatoire) : seulement pendant le trajet ; passe aussi le bus `EN_PANNE` et crée une panne. Les trajets suivants de ce bus apparaissent dans `/a-reaffecter`.

### 5.6 Billets

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| POST | `/api/billets/acheter` | CTR | `201` billet |
| POST | `/api/billets/controler/{numeroBillet}?affectationId=` | CTR, ADM | `200` résultat du contrôle |
| POST | `/api/billets/{id}/annuler` | CAI, ADM | `200` billet annulé |
| GET | `/api/billets/passager/{passagerId}` | PAS (lui-même), CAI, ADM | `200` liste |
| GET | `/api/billets/trajet/{affectationId}` | CAI, EXP, ADM | `200` liste |

**Vendre à bord** — `POST /api/billets/acheter` (espèces implicites ; tarif = tarif de la ligne)

```json
{ "affectationId": 3, "passagerId": null }
```

```json
{
  "id": 1, "numeroBillet": "MLT-2026-9A07B5C2", "dateEmission": "2030-01-15T10:00:00", "statut": "VALIDE",
  "montantPaye": 300.0, "modePaiement": "ESPECES", "referencePaiement": "PAY-78919FB2",
  "passagerId": null, "passagerNomComplet": "Passager ponctuel",
  "affectationId": 3, "ligneNumero": "L-28", "ligneNom": "Ligne 28", "dateTrajet": "2030-01-15", "heureDebut": "10:00:00",
  "busImmatriculation": "AA-29-ML", "vendeurId": 15, "motifAnnulation": null, "dateAnnulation": null,
  "qrCode": "MT1|B|MLT-2026-9A07B5C2|3|5|300|1894701600|SRV.7HeTy1I5Osgpu-rEHXCC5DHtxx...",
  "horsLigne": false
}
```

`qrCode` est à **imprimer tel quel** sur le ticket. `passagerId` (facultatif) rattache le billet au compte du passager.

| Erreur `400` | Cause |
| :--- | :--- |
| Ouvrez votre service avant de vendre des billets. | pas de service receveur ouvert |
| Ce trajet n'a pas encore commencé (départ le … à …). | avant la fenêtre de montée |
| Ce trajet est terminé … / Ce trajet a été interrompu … | trajet fini ou en panne |

**Contrôler un billet** — non consommant (scannable plusieurs fois). `affectationId` = trajet du bus du receveur (**obligatoire**).

```json
{ "transfert": false, "message": "Billet valable sur ce trajet.", "billet": { "...": "billet complet" } }
```

`transfert: true` si le billet vient d'un trajet **interrompu** de la même ligne, le même jour, et n'a jamais été transféré. Erreurs : billet d'un autre trajet, billet annulé, déjà transféré (`400`) ; billet ou trajet inconnu (`404`).

**Annuler** (contre-écriture, le billet n'est jamais supprimé) : `{ "motif": "Double vente par erreur" }` (obligatoire, ≤ 255). Impossible une fois les espèces du service **versées**.

### 5.7 Abonnements

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| GET | `/api/configurations-abonnement/active` | Auth | `200` offre active · `404` aucune |
| GET | `/api/configurations-abonnement` | Auth | `200` liste |
| POST | `/api/configurations-abonnement` | ADM | `201` |
| PUT | `/api/configurations-abonnement/{id}` | ADM | `200` |
| POST | `/api/titres-transport/souscrire` | CAI, ADM | `201` abonnement |
| GET | `/api/titres-transport?page=&taille=` | ADM | `200` page |
| GET | `/api/titres-transport/passager/{passagerId}` | PAS (lui-même), CAI, ADM | `200` liste |
| GET | `/api/titres-transport/{codeTitre}/qr` | PAS (titulaire), CAI, ADM | `200` QR signé |
| POST | `/api/titres-transport/controler/{codeTitre}?affectationId=` | CTR, ADM | `200` abonnement |
| POST | `/api/titres-transport/{codeTitre}/suspendre` | CAI, ADM | `200` |
| POST | `/api/titres-transport/{codeTitre}/reactiver` | CAI, ADM | `200` |

**Offre** : `{ "libelle": "Pass mensuel", "prix": 5000, "dureeJours": 30, "actif": true }` → réponse avec `id` et `dateModification`.

**Souscrire / renouveler** — `{ "passagerId": 60 }`. Si le passager a déjà un titre actif, le nouveau **commence à la fin** du précédent.

```json
{
  "id": 1, "codeTitre": "PASS-2026-0EA4BEA1", "dateDebut": "2030-01-15T10:00:00", "dateFin": "2030-02-14T10:00:00",
  "montantPaye": 5000.0, "statut": "ACTIF", "valideActuellement": true, "passagerId": 60,
  "passagerNomComplet": "Awa Traoré", "modePaiement": "ESPECES", "referencePaiement": "PAY-PASS-AEA04C5D"
}
```

**QR de l'abonnement** (app usager) — valable **48 h** (plafonné à `dateFin`) : le rafraîchir à chaque ouverture de l'app quand le réseau est disponible.

```json
{ "codeTitre": "PASS-2026-BBEF6710", "passagerId": 227,
  "qrCode": "MT1|A|PASS-2026-BBEF6710|227|1894702800|1897294800|1894875600|SRV.pYFve7YK1MoGy...",
  "expireLe": "2030-01-17T10:20:00" }
```

**Contrôler un abonnement à bord** : enregistre la montée. Refusé (`400`) si suspendu, expiré, pas encore commencé, ou **déjà présenté sur ce trajet** (anti-partage).

### 5.8 Services receveur et versements

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| POST | `/api/services-receveur/ouvrir` | CTR | `201` service `OUVERT` |
| GET | `/api/services-receveur/en-cours` | CTR | `200` · `404` aucun service ouvert |
| POST | `/api/services-receveur/{id}/cloturer` | CTR (le sien), CAI, ADM | `200` service `CLOTURE` |
| POST | `/api/services-receveur/{id}/versement` | CAI, ADM | `200` service `VERSE` |
| GET | `/api/services-receveur?statut=` | CAI, ADM | `200` liste (défaut `CLOTURE`) |
| GET | `/api/services-receveur/{id}` | CTR (le sien), CAI, ADM | `200` |

```json
{
  "id": 48, "receveurId": 241, "receveurNomComplet": "Seydou Coulibaly",
  "ouvertLe": "2030-01-15T06:00:00", "clotureLe": "2030-01-15T14:00:00", "statut": "VERSE",
  "nombreVentes": 2, "montantEncaisse": 600.0,
  "montantRemis": 600.0, "ecart": 0.0, "commentaire": null,
  "recuParNomComplet": "Fatou Sangaré", "dateVersement": "2030-01-15T14:10:00"
}
```

- `montantEncaisse` = espèces que le receveur doit détenir (billets annulés exclus), mis à jour en temps réel.
- **Versement** : `{ "montantRemis": 300, "commentaire": "Monnaie manquante" }`. `ecart = montantRemis − montantEncaisse`. **Commentaire obligatoire si écart ≠ 0.**
- Un seul service ouvert par receveur ; pas de nouveau service tant que le précédent n'est pas versé.

### 5.9 Terminaux POS et synchronisation hors ligne

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| POST | `/api/admin/appareils` | ADM | `201` appareil |
| GET | `/api/admin/appareils` | ADM | `200` liste |
| POST | `/api/admin/appareils/{id}/revoquer` | ADM | `200` |
| GET | `/api/sync/donnees-embarquees?appareilCode=&date=` | CTR | `200` |
| POST | `/api/sync/ventes` | CTR | `200` rapport de synchronisation |
| POST | `/api/sync/validations` | CTR | `200` rapport de synchronisation |

**Enrôler un appareil** — `{ "code": "P01", "libelle": "POS bus 12", "clePublique": "MCowBQYDK2VwAyEA..." }`
`code` : 2 à 8 majuscules/chiffres, unique. `clePublique` : clé Ed25519 en Base64 **X.509** (voir §6.3).

**Données embarquées** — à charger au démarrage du service :

```json
{
  "genereLe": "2030-01-15T10:00:00", "date": "2030-01-15", "appareilCode": "P01", "dernierCompteur": 41,
  "clePubliqueServeur": "MCowBQYDK2VwAyEA3279hHPsYAD0uHqlCQjw71ow6jUvIJcP6fvNjjIvcvY=",
  "toleranceAvantDepartMinutes": 15, "delaiTransfertMinutes": 90,
  "trajets": [ { "...": "même format que GET /api/trajets" } ],
  "appareils": [ { "code": "P01", "clePublique": "MCowBQYDK2VwAyEA..." } ],
  "abonnementsSuspendus": ["PASS-2026-0EA4BEA1"]
}
```

**Synchroniser les ventes** — `POST /api/sync/ventes` (500 max par lot) :

```json
{ "appareilCode": "P01", "ventes": [ { "qr": "MT1|B|MLT-P01-42|56|42|300|1894702800|P01.8Zqn0G...", "passagerId": null } ] }
```

**Synchroniser les montées** — `POST /api/sync/validations` (1000 max par lot) :

```json
{ "appareilCode": "P02", "validations": [
  { "idLocal": "7f3c9b2e-01", "affectationId": 59, "dateValidation": "2030-01-15T10:40:00", "qr": "MT1|B|MLT-P01-42|..." }
] }
```

`idLocal` : identifiant **unique généré par l'appareil** (UUID recommandé) ; `qr` : le QR scanné tel quel (billet transféré ou abonnement).

**Réponse** (les deux endpoints) :

```json
{
  "recus": 3, "crees": 1, "dejaSynchronises": 1, "ignores": 0, "rejetes": 1, "anomalies": 1,
  "resultats": [
    { "reference": "MLT-P01-42", "resultat": "CREE", "anomalies": ["VENTE_HORS_FENETRE"], "message": "Vente enregistrée avec anomalies." },
    { "reference": "MLT-P01-41", "resultat": "DEJA_SYNCHRONISE", "anomalies": [], "message": "Déjà synchronisée." },
    { "reference": "MLT-P01-40", "resultat": "REJETE", "anomalies": [], "message": "Signature du billet invalide." }
  ]
}
```

Règle côté POS : **retirer de la file locale** tout élément `CREE`, `DEJA_SYNCHRONISE` ou `IGNORE`. Un `REJETE` est définitif (données invalides) : le conserver pour support, ne pas le renvoyer en boucle.

### 5.10 Rapports, tableau de bord et exports

| Méthode | Route | Rôles | Réponse |
| :--- | :--- | :--- | :--- |
| GET | `/api/rapports/tableau-de-bord?date=` | ADM | `200` |
| GET | `/api/rapports/recettes?date=` | CAI, ADM | `200` |
| GET | `/api/rapports/ecarts?du=&au=` | ADM | `200` liste |
| GET | `/api/rapports/anomalies?du=&au=&inclureResolues=` | ADM | `200` liste |
| GET | `/api/rapports/exports/{ventes\|versements\|validations}.csv?du=&au=` | ADM | `200` fichier CSV |

**Tableau de bord** (une seule requête pour tout l'écran) :

```json
{
  "date": "2030-01-15", "genereLe": "2030-01-15T10:20:00",
  "recettes": { "totalEncaisse": 6500.0, "nombreBillets": 5, "montantBillets": 1500.0, "nombreAbonnements": 1,
                "montantAbonnements": 5000.0, "nombreBilletsAnnules": 1, "montantBilletsAnnules": 300.0, "variationVeillePourcent": null },
  "exploitation": { "nombreTrajets": 3, "trajetsParStatut": { "PLANIFIE": 2, "EN_COURS": 0, "TERMINE": 0, "INTERROMPU": 1 },
                    "trajetsInterrompus": [ { "id": 84, "ligneNumero": "L-621", "heureDebut": "10:15:00", "heureFin": "11:15:00",
                                              "immatriculation": "AA-625-ML", "statut": "INTERROMPU", "capacite": 50, "montees": 1,
                                              "tauxMontees": 2.0, "surcharge": false } ] },
  "frequentation": { "totalMontees": 6, "billets": 5, "monteesAbonnes": 1, "transferts": 0, "abonnesDistincts": 1,
                     "parLigne": [ { "ligneNumero": "L-621", "ligneNom": "Ligne 621", "billets": 5, "monteesAbonnes": 1, "transferts": 0, "total": 6 } ] },
  "remplissage": { "tauxMoyen": 5.9, "trajetsEnSurcharge": 1,
                   "parLigne": [ { "ligneNumero": "L-621", "ligneNom": "Ligne 621", "trajets": 3, "capacite": 102, "montees": 6, "taux": 5.9 } ],
                   "trajetsLesPlusCharges": [ { "id": 83, "ligneNumero": "L-621", "tauxMontees": 250.0, "surcharge": true, "...": "..." } ] },
  "caisse": { "servicesOuverts": 1, "servicesAVerser": 1, "montantAVerser": 300.0, "versementsDuJour": 1,
              "montantVerse": 200.0, "nombreEcarts": 1, "totalEcarts": -100.0 },
  "anomalies": { "nonResolues": 1, "parType": { "MONTANT_DIFFERENT": 1 } },
  "flotte": { "EN_SERVICE": 2, "EN_PANNE": 1, "EN_MAINTENANCE": 0, "AU_DEPOT": 0 },
  "tendance7Jours": [ { "date": "2030-01-09", "totalEncaisse": 0.0, "nombreBillets": 0, "montees": 0 },
                      { "...": "..." },
                      { "date": "2030-01-15", "totalEncaisse": 6500.0, "nombreBillets": 5, "montees": 6 } ]
}
```

> Libellé d'affichage conseillé pour `tauxMontees` / `taux` : **« montées / capacité »**. En urbain, ce taux **dépasse normalement 100 %** (rotation des passagers sur le trajet).

**Recettes du jour** : totaux + `parAgent` (`agentId`, `agentNomComplet`, billets, abonnements, `total`) + `parLigne`.

**Écarts de caisse** : `[{ "serviceId", "receveurId", "receveurNomComplet", "dateVersement", "montantAttendu", "montantRemis", "ecart", "commentaire", "recuParNomComplet" }]`.

**Anomalies** : `[{ "id", "type", "description", "detecteeLe", "agentId", "agentNomComplet", "appareilCode", "affectationId", "numeroBillet", "resolue" }]`. Par défaut seules les anomalies **non résolues** sont renvoyées.

**Exports CSV** — 92 jours maximum. `Content-Type: text/csv;charset=UTF-8`, `Content-Disposition: attachment; filename="malitrans-ventes-2030-01-01-2030-01-31.csv"`. Séparateur `;`, BOM UTF-8 (ouverture directe dans Excel français). Côté Laravel : relayer le flux et l'en-tête `Content-Disposition` tels quels.

```text
date;type;reference;ligne;trajet_id;depart;bus;montant_fcfa;statut;agent;service_id;appareil;hors_ligne;motif_annulation
2030-01-15T10:20;BILLET;MLT-2026-CD7431FC;L-641;86;10:00;AA-642-ML;300;VALIDE;Seydou Coulibaly;62;;non;
2030-01-15T10:20;BILLET;MLT-2026-9F616D0A;L-641;87;10:15;AA-645-ML;300;ANNULE;Seydou Coulibaly;62;;non;Erreur
2030-01-15T10:20;ABONNEMENT;PASS-2026-9803AA2D;;;;;5000;ACTIF;Fatou Sangaré;;;non;
```

---

## 6. QR codes signés (format MT1)

### 6.1 Structure

```text
{contenu}.{signature}
```

- `contenu` : champs séparés par `|`, **c'est exactement cette chaîne (UTF-8) qui est signée**.
- `signature` : signature **Ed25519** du contenu, encodée en **Base64 URL-safe sans padding** (`-` et `_`, pas de `=`).
- Le dernier `.` de la chaîne sépare contenu et signature.

| Type | Contenu |
| :--- | :--- |
| Billet | `MT1|B|{numeroBillet}|{affectationId}|{ligneId}|{montant}|{emissionEpoch}|{signataire}` |
| Abonnement | `MT1|A|{codeTitre}|{passagerId}|{debutEpoch}|{finEpoch}|{expireEpoch}|SRV` |

- Les dates `…Epoch` sont des **secondes Unix** (aucune ambiguïté de fuseau).
- `montant` : entier en FCFA.
- `signataire` : `SRV` (serveur : billets vendus en ligne et abonnements) ou **code de l'appareil** POS émetteur (billets vendus hors ligne).

### 6.2 Vérifier un QR (POS, hors ligne)

1. Couper sur le dernier `.` → `contenu`, `signature`.
2. Lire le `signataire` (dernier champ du contenu) → clé publique : `clePubliqueServeur` si `SRV`, sinon la clé de l'appareil dans `appareils` (données embarquées). Clé inconnue → **refuser**.
3. Vérifier la signature Ed25519 de `contenu` avec cette clé. Invalide → **refuser** (QR falsifié).
4. Appliquer les règles métier : abonnement suspendu (liste `abonnementsSuspendus`), période, `expireEpoch`, anti-partage sur le trajet ; billet du trajet courant ou transfert (§7.3).

### 6.3 Clés Ed25519 (Flutter)

Le serveur échange les clés publiques au format **X.509 (SubjectPublicKeyInfo) encodé en Base64**. Pour Ed25519, c'est un **préfixe fixe de 12 octets** suivi des 32 octets de la clé brute :

```text
X.509 = 30 2A 30 05 06 03 2B 65 70 03 21 00 || clé brute (32 octets)      (Base64 commence toujours par "MCowBQYDK2VwAyEA")
```

Exemple avec le package Dart [`cryptography`](https://pub.dev/packages/cryptography) :

```dart
import 'dart:convert';
import 'dart:typed_data';
import 'package:cryptography/cryptography.dart';

const _prefixeX509 = [0x30, 0x2A, 0x30, 0x05, 0x06, 0x03, 0x2B, 0x65, 0x70, 0x03, 0x21, 0x00];
final _ed25519 = Ed25519();

/// Clé publique au format attendu par POST /api/admin/appareils (Base64 X.509).
Future<String> clePubliqueX509(SimpleKeyPair cles) async {
  final brute = (await cles.extractPublicKey()).bytes;           // 32 octets
  return base64Encode(Uint8List.fromList([..._prefixeX509, ...brute]));
}

/// Construit et signe le QR d'un billet vendu hors ligne.
Future<String> qrBillet({required SimpleKeyPair cles, required String codeAppareil, required int compteur,
    required int affectationId, required int ligneId, required int montant, required DateTime emission}) async {
  final contenu = ['MT1', 'B', 'MLT-$codeAppareil-$compteur', '$affectationId', '$ligneId', '$montant',
                   '${emission.millisecondsSinceEpoch ~/ 1000}', codeAppareil].join('|');
  final signature = await _ed25519.sign(utf8.encode(contenu), keyPair: cles);
  return '$contenu.${base64Url.encode(signature.bytes).replaceAll('=', '')}';
}

/// Vérifie un QR scanné avec une clé publique Base64 X.509 (serveur ou autre appareil).
Future<bool> signatureValide(String qr, String clePubliqueX509Base64) async {
  final point = qr.lastIndexOf('.');
  if (point <= 0) return false;
  final contenu = qr.substring(0, point);
  var sig = qr.substring(point + 1);
  sig = sig.padRight(sig.length + (4 - sig.length % 4) % 4, '=');  // rétablir le padding Base64
  final x509 = base64Decode(clePubliqueX509Base64);
  final cle = SimplePublicKey(x509.sublist(x509.length - 32), type: KeyPairType.ed25519);
  return _ed25519.verify(utf8.encode(contenu), signature: Signature(base64Url.decode(sig), publicKey: cle));
}
```

La paire de clés de l'appareil est générée **une seule fois** (au premier lancement) et la clé privée est conservée dans `flutter_secure_storage` ; elle ne quitte jamais l'appareil.

---

## 7. Mode hors ligne du POS

### 7.1 Enrôlement (une fois par appareil)

1. L'app génère sa paire Ed25519 et affiche son code (ex. `P01`) et sa clé publique X.509 (texte ou QR).
2. L'admin l'enregistre dans le back-office : `POST /api/admin/appareils`.
3. Appareil perdu / volé : `POST /api/admin/appareils/{id}/revoquer` (ses ventes postérieures seront rejetées).

### 7.2 Vente hors ligne

- Numéro : `MLT-{codeAppareil}-{compteur}`, compteur **strictement croissant** et persistant sur l'appareil.
- Au démarrage : `compteur = max(compteur local, dernierCompteur des données embarquées)` (reprise après réinstallation).
- Construire et signer le QR (§6.3), l'imprimer, **mettre la vente en file locale**.
- Fenêtre de montée : de `heureDebut − toleranceAvantDepartMinutes` à `heureFin`.
- Réutiliser un numéro déjà synchronisé avec un contenu différent → `REJETE` « Conflit … ».

### 7.3 Contrôle hors ligne

| Titre scanné | Accepter si… |
| :--- | :--- |
| Abonnement | signature valide, non suspendu, dans sa période, QR non expiré, pas déjà scanné sur ce trajet par cet appareil |
| Billet du trajet courant | signature valide (simple vérification, rien à synchroniser) |
| Billet d'un autre trajet (transfert après panne) | **même ligne, même jour**, trajet d'origine **antérieur**, émis il y a **moins de `delaiTransfertMinutes`** (90), pas déjà accepté en transfert par cet appareil |

Chaque montée acceptée (abonnement ou transfert) est mise en file avec un `idLocal` unique, puis synchronisée via `/api/sync/validations`.

### 7.4 Ce que vérifie le serveur à la synchronisation

Rien n'est annulé après coup (le passager a voyagé, l'argent a été encaissé). Les irrégularités deviennent des **anomalies** visibles dans `GET /api/rapports/anomalies` :

| Anomalie | Détectée quand |
| :--- | :--- |
| `VENTE_HORS_FENETRE` | vente horodatée hors de la fenêtre de montée ou après l'interruption du trajet |
| `VENTE_SANS_SERVICE` | aucun service receveur ouvert (ou déjà versé) à l'heure de la vente |
| `MONTANT_DIFFERENT` | montant du QR ≠ tarif de la ligne |
| `TRANSFERT_NON_JUSTIFIE` | trajet d'origine jamais interrompu |
| `TRANSFERT_MULTIPLE` | billet transféré sur plusieurs bus |
| `DELAI_TRANSFERT_DEPASSE` | transfert au-delà de 90 min après l'émission |
| `TRANSFERT_HORS_REGLE` | autre ligne, autre jour ou trajet antérieur |
| `BILLET_INCONNU` | transfert reçu avant la vente du billet — **résolue automatiquement** quand la vente arrive |
| `BILLET_ANNULE_UTILISE` | billet annulé accepté à bord |
| `ABONNEMENT_INVALIDE` | abonnement suspendu, hors période ou QR expiré |
| `ABONNEMENT_DEJA_PRESENTE` | même abonnement présenté plusieurs fois sur un trajet |

Ordre recommandé : **ventes d'abord, validations ensuite**. Les deux endpoints sont **idempotents** : en cas de doute (timeout réseau), renvoyer le même lot sans risque.

---

## 8. Énumérations

| Énumération | Valeurs |
| :--- | :--- |
| `RoleUtilisateur` | `ROLE_ADMIN`, `ROLE_CAISSIER`, `ROLE_CONTROLEUR`, `ROLE_CHAUFFEUR`, `ROLE_PASSAGER`, `ROLE_MECANICIEN`, `RESPONSABLE_FLOTTE`, `AGENT_EXPLOITATION` |
| `StatutUtilisateur` | `ACTIF`, `INACTIF`, `SUSPENDU` |
| `StatutTrajet` | `PLANIFIE`, `EN_COURS`, `TERMINE`, `INTERROMPU` |
| `StatutVehicule` | `EN_SERVICE`, `EN_PANNE`, `EN_MAINTENANCE`, `AU_DEPOT` |
| `StatutBillet` | `VALIDE`, `ANNULE` |
| `StatutTitreTransport` | `ACTIF`, `EXPIRE`, `SUSPENDU` |
| `StatutService` | `OUVERT`, `CLOTURE`, `VERSE` |
| `ModePaiement` | `ESPECES` |
| `TypePaiement` | `BILLET`, `TITRE_TRANSPORT` |
| `TypeValidation` | `MONTEE_ABONNE`, `TRANSFERT_BILLET` |
| `ResultatSynchro` | `CREE`, `DEJA_SYNCHRONISE`, `IGNORE`, `REJETE` |
| `TypeAnomalie` | voir §7.4 |

Une valeur d'énumération invalide dans une requête renvoie `400` « Le corps ou les paramètres de la requête sont mal formés. »

---

## 9. Maintenir cette documentation

- `./mvnw test` (Docker requis) exécute la suite d'intégration et produit :
  - `target/api-couverture.md` : endpoints déclarés **vs** endpoints réellement appelés par les tests (objectif : 100 %) ;
  - `target/api-exemples.md` : un exemple **réel** de requête/réponse (succès et erreur) par endpoint.
- Tout nouvel endpoint doit être couvert par un test (il apparaîtra sinon non coché dans `api-couverture.md`) et ajouté à ce document.
- Swagger UI (`/swagger-ui.html`) reste la référence générée automatiquement pour les schémas exacts des DTO.
