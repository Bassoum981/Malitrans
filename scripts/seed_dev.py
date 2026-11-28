#!/usr/bin/env python3
"""
Jeu de données de développement MaliTrans, créé via l'API (backend démarré).
Fonctionne avec H2 comme avec MySQL. Python 3.8+ standard, aucune dépendance.

    python3 scripts/seed_dev.py                     # jeu minimal
    python3 scripts/seed_dev.py --volume            # + réseau complet, personnel, passagers, activité du jour
    python3 scripts/seed_dev.py --volume --jours 14 # trajets planifiés sur 14 jours
    python3 scripts/seed_dev.py --url http://192.168.1.20:8080 --admin-password MonMotDePasse

Jeu minimal (toujours créé) :
  - controleur@malitrans.ml, caissier@malitrans.ml, chauffeur1@ / chauffeur2@malitrans.ml,
    passager@malitrans.ml (abonné) — mot de passe Secret123! (modifiable : --mot-de-passe)
  - lignes L-1 et L-2 avec arrêts, deux bus, offre « Pass mensuel », trajets du jour.

Avec --volume, en plus :
  - 10 lignes de Bamako (L-3 à L-12) avec leurs arrêts réels (quartiers, communes) ;
  - 15 chauffeurs, 6 contrôleurs, 3 caissiers, 14 bus (dont 2 hors service) ;
  - 50 passagers aux noms maliens, dont ~60 % abonnés et quelques abonnements suspendus ;
  - les rotations de trajets d'aujourd'hui et des N jours suivants (05:30 → 22:00) ;
  - l'activité du jour : trajets démarrés, services receveurs ouverts, billets vendus,
    abonnés contrôlés, un service versé avec écart, une panne.

Relançable sans risque : ce qui existe déjà est réutilisé, rien n'est créé en double.
Limite : l'API refuse les ventes hors de la fenêtre d'un trajet, donc aucune vente n'est
créée sur les jours passés (seulement l'activité du moment).
"""
import argparse
import json
import random
import sys
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from datetime import date, datetime, timedelta

# --------------------------------------------------------------------------- API


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")
        self.token = None

    def call(self, method, path, body=None):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if self.token:
            req.add_header("Authorization", "Bearer " + self.token)
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                raw = r.read()
                return r.status, (json.loads(raw) if raw else None)
        except urllib.error.HTTPError as e:
            raw = e.read()
            try:
                payload = json.loads(raw)
            except ValueError:
                payload = raw.decode(errors="replace")
            return e.code, payload
        except urllib.error.URLError as e:
            sys.exit(f"Backend injoignable sur {self.base} ({e.reason}). Est-il démarré ?")

    def must(self, method, path, body=None):
        status, payload = self.call(method, path, body)
        if status not in (200, 201, 204):
            message = payload.get("message") if isinstance(payload, dict) else payload
            sys.exit(f"ÉCHEC {method} {path} -> {status} : {message}")
        return payload

    def login(self, email, mdp):
        status, payload = self.call("POST", "/api/auth/connexion", {"email": email, "motDePasse": mdp})
        if status != 200:
            sys.exit(f"Connexion impossible pour {email} ({status}). Vérifiez les identifiants (--admin-email / --admin-password).")
        self.token = payload["token"]

    def en_tant_que(self, email, mdp):
        """Nouvelle session (le token admin reste dans self)."""
        autre = Api(self.base)
        autre.login(email, mdp)
        return autre


def trouver(liste, cle, valeur):
    return next((x for x in liste if str(x.get(cle, "")).lower() == str(valeur).lower()), None)


def message_de(payload):
    return payload.get("message") if isinstance(payload, dict) else str(payload)


def ascii_min(texte):
    return "".join(c for c in unicodedata.normalize("NFD", texte) if unicodedata.category(c) != "Mn").lower().replace(" ", "")


def compteur():
    stats = {"crees": 0, "existants": 0}

    def noter(cree):
        stats["crees" if cree else "existants"] += 1

    return stats, noter


# --------------------------------------------------------------- Données de base

PRENOMS_H = ["Moussa", "Mamadou", "Ibrahim", "Oumar", "Seydou", "Bakary", "Souleymane", "Adama", "Abdoulaye",
             "Boubacar", "Modibo", "Sékou", "Drissa", "Lassine", "Youssouf", "Amadou", "Siaka", "Cheick", "Issa"]
PRENOMS_F = ["Aminata", "Fatoumata", "Awa", "Mariam", "Kadiatou", "Oumou", "Rokia", "Salimata", "Assétou",
             "Djeneba", "Hawa", "Nana", "Kadidia", "Ramata", "Bintou", "Aïssata", "Korotoumou", "Maïmouna"]
NOMS = ["Traoré", "Keïta", "Coulibaly", "Diarra", "Sangaré", "Konaté", "Diallo", "Touré", "Cissé", "Dembélé",
        "Sidibé", "Camara", "Maïga", "Sylla", "Doumbia", "Kanté", "Bagayoko", "Samaké", "Diakité", "Koné"]

# Lignes du jeu « volume » : numéro, nom, tarif, couleur, arrêts (nom, quartier, commune)
LIGNES_VOLUME = [
    ("L-3", "Banconi - Grand Marché", 250, "#2F9E44", [
        ("Banconi", "Banconi", "Commune I"), ("Korofina Nord", "Korofina", "Commune I"),
        ("Hippodrome", "Hippodrome", "Commune II"), ("Médina Coura", "Médina Coura", "Commune II"),
        ("Gare ferroviaire", "Bamako-Coura", "Commune III"), ("Grand Marché", "Centre commercial", "Commune III")]),
    ("L-4", "Yirimadio - Place de l'Indépendance", 300, "#7048E8", [
        ("Yirimadio", "Yirimadio", "Commune VI"), ("Sogoniko", "Sogoniko", "Commune VI"),
        ("Faladié Sokoro", "Faladié", "Commune VI"), ("Pont Fahd", "Badalabougou", "Commune V"),
        ("Place de l'Indépendance", "Centre commercial", "Commune III")]),
    ("L-5", "Sébénikoro - Gare", 250, "#D6336C", [
        ("Sébénikoro", "Sébénikoro", "Commune IV"), ("Djicoroni Para", "Djicoroni Para", "Commune IV"),
        ("Lafiabougou", "Lafiabougou", "Commune IV"), ("Hamdallaye Marché", "Hamdallaye", "Commune IV"),
        ("Ouolofobougou", "Ouolofobougou", "Commune III"), ("Gare ferroviaire", "Bamako-Coura", "Commune III")]),
    ("L-6", "Niamakoro - Hippodrome", 300, "#1098AD", [
        ("Niamakoro", "Niamakoro", "Commune VI"), ("Magnambougou", "Magnambougou", "Commune VI"),
        ("Daoudabougou", "Daoudabougou", "Commune V"), ("Pont des Martyrs", "Badalabougou", "Commune V"),
        ("Quinzambougou", "Quinzambougou", "Commune II"), ("Hippodrome", "Hippodrome", "Commune II")]),
    ("L-7", "Sotuba - ACI 2000", 300, "#F59F00", [
        ("Sotuba", "Sotuba", "Commune I"), ("Djelibougou", "Djelibougou", "Commune I"),
        ("Boulkassoumbougou", "Boulkassoumbougou", "Commune I"), ("Niarela", "Niarela", "Commune II"),
        ("Badialan", "Badialan", "Commune III"), ("ACI 2000", "Hamdallaye", "Commune IV")]),
    ("L-8", "Point G - Sabalibougou", 250, "#C92A2A", [
        ("Point G", "Point G", "Commune III"), ("Dravéla", "Dravéla", "Commune III"),
        ("Hôpital Gabriel Touré", "Centre commercial", "Commune III"), ("Badalabougou", "Badalabougou", "Commune V"),
        ("Torokorobougou", "Torokorobougou", "Commune V"), ("Sabalibougou", "Sabalibougou", "Commune V")]),
    ("L-9", "Aéroport Sénou - Grand Marché", 400, "#364FC7", [
        ("Aéroport Sénou", "Sénou", "Commune VI"), ("Sénou Village", "Sénou", "Commune VI"),
        ("Yirimadio Marché", "Yirimadio", "Commune VI"), ("Sogoniko", "Sogoniko", "Commune VI"),
        ("Tour de l'Afrique", "Badalabougou", "Commune V"), ("Grand Marché", "Centre commercial", "Commune III")]),
    ("L-10", "Doumanzana - Bagadadji", 200, "#5C940D", [
        ("Doumanzana", "Doumanzana", "Commune I"), ("Fadjiguila", "Fadjiguila", "Commune I"),
        ("Korofina Sud", "Korofina", "Commune I"), ("Bozola", "Bozola", "Commune II"),
        ("Bagadadji", "Bagadadji", "Commune II")]),
    ("L-11", "Sokorodji - Kalaban Coura", 250, "#E64980", [
        ("Sokorodji", "Sokorodji", "Commune VI"), ("Niamakoro Cité", "Niamakoro", "Commune VI"),
        ("Daoudabougou", "Daoudabougou", "Commune V"), ("Quartier Mali", "Quartier Mali", "Commune V"),
        ("Kalaban Coura", "Kalaban Coura", "Commune V")]),
    ("L-12", "Taliko - N'Tomikorobougou", 250, "#495057", [
        ("Taliko", "Taliko", "Commune IV"), ("Lassa", "Lassa", "Commune IV"),
        ("Lafiabougou Marché", "Lafiabougou", "Commune IV"), ("Badialan", "Badialan", "Commune III"),
        ("Darsalam", "Darsalam", "Commune III"), ("N'Tomikorobougou", "N'Tomikorobougou", "Commune III")]),
]

MARQUES_BUS = [("Tata", "LP 909"), ("Ashok Leyland", "Falcon"), ("Yutong", "ZK6118"), ("King Long", "XMQ6900")]


# ------------------------------------------------------------- Création unitaire


def employe(api, existants, type_, email, mdp, corps):
    trouve = trouver(existants, "email", email)
    if trouve:
        return trouve, False
    cree = api.must("POST", f"/api/admin/employes/{type_}", {"email": email, "motDePasse": mdp, **corps})
    existants.append(cree)
    return cree, True


def ligne(api, existantes, numero, nom, tarif, couleur, distance):
    trouvee = trouver(existantes, "numero", numero)
    if trouvee:
        return trouvee, False
    creee = api.must("POST", "/api/admin/lignes",
                     {"numero": numero, "nom": nom, "tarif": tarif, "couleur": couleur, "distance": distance})
    existantes.append(creee)
    return creee, True


def arrets(api, ligne_, liste):
    if api.must("GET", f"/api/lignes/{ligne_['id']}").get("arrets"):
        return False
    for ordre, (nom, quartier, commune) in enumerate(liste, start=1):
        api.must("POST", f"/api/admin/lignes/{ligne_['id']}/arrets",
                 {"nom": nom, "ordre": ordre, "quartier": quartier, "commune": commune})
    return True


def vehicule(api, existants, numero, immat, etat="EN_SERVICE", marque=("Tata", "LP 909"), annee=2024):
    trouve = trouver(existants, "immatriculation", immat)
    if trouve:
        return trouve, False
    cree = api.must("POST", "/api/admin/vehicules", {
        "numeroBus": numero, "immatriculation": immat, "marque": marque[0], "modele": marque[1],
        "annee": annee, "capaciteAssise": 32, "capaciteDebout": 28, "etat": etat, "gpsActif": True})
    existants.append(cree)
    return cree, True


def tous_les_passagers(api):
    passagers, page = [], 0
    while True:
        p = api.must("GET", f"/api/auth/passagers?page={page}&taille=100")
        passagers.extend(p["contenu"])
        page += 1
        if page >= p["totalPages"]:
            return passagers


def passager(api, existants, email, mdp, prenom, nom, telephone):
    trouve = trouver(existants, "email", email)
    if trouve:
        return trouve, False
    status, cree = api.call("POST", "/api/auth/passagers/inscription",
                            {"email": email, "motDePasse": mdp, "nom": nom, "prenom": prenom, "telephone": telephone})
    if status not in (200, 201):
        sys.exit(f"Inscription impossible pour {email} : {message_de(cree)}")
    existants.append(cree)
    return cree, True


def trajets_du_jour(api, ligne_id, jour):
    return api.must("GET", f"/api/trajets?ligneId={ligne_id}&date={jour.isoformat()}&aVenir=false")


# ------------------------------------------------------------------ Jeu minimal


def jeu_minimal(api, mdp):
    def log(quoi, obj, cree):
        print(f"  {'+ créé   ' if cree else '= existant'} {quoi} (id {obj['id']})")

    print("Jeu minimal")
    ctrs = api.must("GET", "/api/admin/employes/controleurs")
    ctr, c = employe(api, ctrs, "controleurs", "controleur@malitrans.ml", mdp, {
        "nom": "Coulibaly", "prenom": "Seydou", "telephone": "+22370000010",
        "matricule": "CTR-001", "zone": "Bamako Centre"})
    log("contrôleur controleur@malitrans.ml", ctr, c)
    cais = api.must("GET", "/api/admin/employes/caissiers")
    cai, c = employe(api, cais, "caissiers", "caissier@malitrans.ml", mdp, {
        "nom": "Sangaré", "prenom": "Fatou", "telephone": "+22370000011",
        "matricule": "CAI-001", "salaire": 120000, "caisseId": "CAISSE-01", "zone": "Bamako Centre"})
    log("caissier caissier@malitrans.ml", cai, c)
    chfs = api.must("GET", "/api/admin/employes/chauffeurs")
    chauffeurs = []
    for i, (prenom, nom) in enumerate([("Moussa", "Keita"), ("Awa", "Diarra")], start=1):
        ch, c = employe(api, chfs, "chauffeurs", f"chauffeur{i}@malitrans.ml", mdp, {
            "nom": nom, "prenom": prenom, "telephone": f"+2237000002{i}",
            "matricule": f"CHF-00{i}", "salaire": 150000, "numeroPermis": f"PERM-00{i}",
            "categoriePermis": "D", "dateExpirationPermis": "2032-01-01"})
        log(f"chauffeur chauffeur{i}@malitrans.ml", ch, c)
        chauffeurs.append(ch)

    lignes_existantes = api.must("GET", "/api/admin/lignes")
    lignes = []
    arrets_base = {
        "L-1": [("Kalaban Coura", "Kalaban Coura", "Commune V"), ("Baco Djicoroni", "Baco Djicoroni", "Commune V"),
                ("Pont des Martyrs", "Badalabougou", "Commune V"), ("Grand Marché", "Centre-ville", "Commune III")],
        "L-2": [("Banankabougou", "Banankabougou", "Commune VI"), ("Faladié", "Faladié", "Commune VI"),
                ("Tour de l'Afrique", "Badalabougou", "Commune V"), ("ACI 2000", "Hamdallaye", "Commune IV")],
    }
    for numero, nom, tarif, couleur in [("L-1", "Kalaban - Centre", 250, "#1F6FEB"),
                                        ("L-2", "Banankabougou - ACI 2000", 300, "#E8590C")]:
        l, c = ligne(api, lignes_existantes, numero, nom, tarif, couleur, 12.5)
        log(f"ligne {numero}", l, c)
        if arrets(api, l, arrets_base[numero]):
            print(f"  + créé    arrêts de {numero}")
        lignes.append(l)

    vehicules = api.must("GET", "/api/admin/vehicules")
    bus = []
    for i in (1, 2):
        v, c = vehicule(api, vehicules, f"B-{i:02d}", f"BKO-{1000 + i}-ML")
        log(f"bus {v['immatriculation']}", v, c)
        bus.append(v)

    maintenant = datetime.now().replace(second=0, microsecond=0)
    fin_journee = maintenant.replace(hour=23, minute=59)
    creneaux = [(maintenant - timedelta(minutes=5), maintenant + timedelta(hours=2)),
                (maintenant + timedelta(hours=2, minutes=15), maintenant + timedelta(hours=4))]
    for l, chauffeur, v in zip(lignes, chauffeurs, bus):
        if trajets_du_jour(api, l["id"], maintenant.date()):
            print(f"  = existant trajets d'aujourd'hui sur {l['numero']}")
            continue
        for debut, fin in creneaux:
            if debut.date() != maintenant.date() or fin > fin_journee:
                continue
            api.must("POST", "/api/admin/affectations", {
                "date": maintenant.date().isoformat(), "heureDebut": f"{debut:%H:%M}", "heureFin": f"{fin:%H:%M}",
                "chauffeurId": chauffeur["id"], "vehiculeId": v["id"], "ligneId": l["id"]})
        print(f"  + créé    trajets d'aujourd'hui sur {l['numero']}")

    offres = api.must("GET", "/api/configurations-abonnement")
    offre = next((o for o in offres if o.get("actif")), None)
    c = offre is None
    if c:
        offre = api.must("POST", "/api/configurations-abonnement",
                         {"libelle": "Pass mensuel", "prix": 5000, "dureeJours": 30, "actif": True})
    log("offre active", offre, c)

    existants = tous_les_passagers(api)
    p, c = passager(api, existants, "passager@malitrans.ml", mdp, "Awa", "Traoré", "+22370000030")
    log("passager passager@malitrans.ml", p, c)
    titres = api.must("GET", f"/api/titres-transport/passager/{p['id']}")
    if not any(t.get("valideActuellement") for t in titres):
        api.en_tant_que("caissier@malitrans.ml", mdp).must("POST", "/api/titres-transport/souscrire", {"passagerId": p["id"]})
        print("  + créé    abonnement du passager")


# ------------------------------------------------------------------ Jeu volume


def personne(rng, i):
    feminin = rng.random() < 0.45
    prenom = rng.choice(PRENOMS_F if feminin else PRENOMS_H)
    nom = rng.choice(NOMS)
    telephone = f"+223{rng.choice(['65', '66', '70', '74', '76', '79', '90', '93'])}{rng.randint(0, 999999):06d}"
    return prenom, nom, telephone


def jeu_volume(api, mdp, jours):
    rng = random.Random(2026)  # même graine = mêmes données à chaque exécution
    aujourdhui = date.today()

    # ---- Personnel
    print("\nPersonnel")
    stats, noter = compteur()
    chfs = api.must("GET", "/api/admin/employes/chauffeurs")
    chauffeurs = []
    for i in range(1, 16):
        prenom, nom, tel = personne(rng, i)
        ch, c = employe(api, chfs, "chauffeurs", f"{ascii_min(prenom)}.{ascii_min(nom)}.chf{i:02d}@malitrans.ml", mdp, {
            "nom": nom, "prenom": prenom, "telephone": tel, "matricule": f"CHF-{100 + i}",
            "dateEmbauche": f"20{rng.randint(18, 25)}-0{rng.randint(1, 9)}-15", "service": "Exploitation",
            "salaire": rng.choice([140000, 150000, 165000]), "numeroPermis": f"PERM-{100 + i}",
            "categoriePermis": "D", "dateExpirationPermis": f"20{rng.randint(28, 33)}-12-31"})
        noter(c)
        chauffeurs.append(ch)
    ctrs = api.must("GET", "/api/admin/employes/controleurs")
    controleurs = []
    for i in range(1, 7):
        prenom, nom, tel = personne(rng, i)
        email = f"controleur{i:02d}@malitrans.ml"
        ct, c = employe(api, ctrs, "controleurs", email, mdp, {
            "nom": nom, "prenom": prenom, "telephone": tel, "matricule": f"CTR-{100 + i}",
            "zone": rng.choice(["Rive gauche", "Rive droite", "Centre"])})
        noter(c)
        controleurs.append((email, ct))
    cais = api.must("GET", "/api/admin/employes/caissiers")
    caissiers = []
    for i in range(1, 4):
        prenom, nom, tel = personne(rng, i)
        email = f"caissier{i:02d}@malitrans.ml"
        ca, c = employe(api, cais, "caissiers", email, mdp, {
            "nom": nom, "prenom": prenom, "telephone": tel, "matricule": f"CAI-{100 + i}", "salaire": 120000,
            "caisseId": f"CAISSE-{10 + i}", "zone": ["Grand Marché", "Gare", "Faladié"][i - 1]})
        noter(c)
        caissiers.append((email, ca))
    print(f"  15 chauffeurs, 6 contrôleurs, 3 caissiers : {stats['crees']} créé(s), {stats['existants']} existant(s)")

    # ---- Réseau
    print("Réseau")
    stats, noter = compteur()
    existantes = api.must("GET", "/api/admin/lignes")
    lignes = []
    for numero, nom, tarif, couleur, liste in LIGNES_VOLUME:
        l, c = ligne(api, existantes, numero, nom, tarif, couleur, round(rng.uniform(8, 22), 1))
        noter(c)
        arrets(api, l, liste)
        lignes.append(l)
    lignes += [trouver(existantes, "numero", "L-1"), trouver(existantes, "numero", "L-2")]
    print(f"  {len(LIGNES_VOLUME)} lignes avec arrêts : {stats['crees']} créée(s), {stats['existants']} existante(s)")

    # ---- Flotte : un bus par ligne + 2 hors service
    print("Flotte")
    stats, noter = compteur()
    vehicules = api.must("GET", "/api/admin/vehicules")
    bus = []
    for i in range(1, 13):
        v, c = vehicule(api, vehicules, f"B-{10 + i}", f"BKO-{1100 + i}-ML",
                        marque=rng.choice(MARQUES_BUS), annee=rng.randint(2018, 2025))
        noter(c)
        bus.append(v)
    for i, etat in ((13, "EN_MAINTENANCE"), (14, "AU_DEPOT")):
        _, c = vehicule(api, vehicules, f"B-{10 + i}", f"BKO-{1100 + i}-ML", etat=etat, marque=rng.choice(MARQUES_BUS))
        noter(c)
    print(f"  14 bus : {stats['crees']} créé(s), {stats['existants']} existant(s)")

    # ---- Trajets : chaque ligne a son couple (chauffeur, bus), rotations de 05:30 à 22:00
    print(f"Trajets (aujourd'hui + {jours} jour(s))")
    maintenant = datetime.now()
    total, ignores, refuses = 0, 0, set()
    for idx, l in enumerate(lignes):
        chauffeur, v = chauffeurs[idx], bus[idx]
        if v.get("etat") not in (None, "EN_SERVICE"):
            # Bus en panne / maintenance (ex. panne de démonstration) : pas de nouvelle rotation
            refuses.add(f"{l['numero']} (bus {v['immatriculation']} {v['etat']})")
            continue
        duree = 40 + (idx % 4) * 5          # 40 à 55 min selon la ligne
        decalage = (idx * 7) % 30            # départs décalés entre lignes
        for j in range(jours + 1):
            jour = aujourdhui + timedelta(days=j)
            if trajets_du_jour(api, l["id"], jour):
                ignores += 1
                continue
            debut = datetime.combine(jour, datetime.min.time()).replace(hour=5, minute=30) + timedelta(minutes=decalage)
            limite = debut.replace(hour=22, minute=0)
            while debut + timedelta(minutes=duree) <= limite:
                fin = debut + timedelta(minutes=duree)
                if fin > maintenant:  # pas de trajet déjà terminé aujourd'hui
                    status, payload = api.call("POST", "/api/admin/affectations", {
                        "date": jour.isoformat(), "heureDebut": f"{debut:%H:%M}", "heureFin": f"{fin:%H:%M}",
                        "chauffeurId": chauffeur["id"], "vehiculeId": v["id"], "ligneId": l["id"]})
                    if status == 201:
                        total += 1
                    else:
                        refuses.add(f"{l['numero']} ({message_de(payload)})")
                debut = fin + timedelta(minutes=15)
    print(f"  {total} trajet(s) créé(s), {ignores} journée(s)/ligne déjà planifiée(s)")
    for r in sorted(refuses):
        print(f"  ! non planifié : {r}")

    # ---- Passagers et abonnements
    print("Passagers et abonnements")
    existants = tous_les_passagers(api)
    passagers, crees = [], 0
    for i in range(1, 51):
        prenom, nom, tel = personne(rng, i)
        email = f"{ascii_min(prenom)}.{ascii_min(nom)}{i:02d}@exemple.ml"
        p, c = passager(api, existants, email, mdp, prenom, nom, tel)
        crees += c
        passagers.append(p)
    caissier = api.en_tant_que(caissiers[0][0], mdp)
    abonnes, souscrits, suspendus = [], 0, 0
    for i, p in enumerate(passagers):
        if rng.random() > 0.6:
            continue
        titres = api.must("GET", f"/api/titres-transport/passager/{p['id']}")
        titre = next((t for t in titres if t.get("statut") in ("ACTIF", "SUSPENDU")), None)
        if titre is None:
            titre = caissier.must("POST", "/api/titres-transport/souscrire", {"passagerId": p["id"]})
            souscrits += 1
            if i % 9 == 0:  # quelques abonnements suspendus (fraude, perte…)
                caissier.must("POST", f"/api/titres-transport/{titre['codeTitre']}/suspendre")
                suspendus += 1
                continue
        if titre.get("valideActuellement") and titre.get("statut") == "ACTIF":
            abonnes.append(titre["codeTitre"])
    print(f"  50 passagers ({crees} créé(s)) ; {souscrits} abonnement(s) souscrit(s), dont {suspendus} suspendu(s) ; "
          f"{len(abonnes)} abonné(s) actif(s)")

    activite_du_jour(api, mdp, rng, lignes, controleurs, caissiers, passagers, abonnes)


def activite_du_jour(api, mdp, rng, lignes, controleurs, caissiers, passagers, abonnes):
    """Trajets en cours, receveurs en service, ventes et contrôles du moment."""
    print("Activité du jour")
    maintenant = datetime.now()
    numeros = {l["id"]: l["numero"] for l in lignes}
    ouverts = []
    for t in api.must("GET", f"/api/trajets?date={date.today().isoformat()}&aVenir=true"):
        if t["ligneId"] not in numeros or numeros[t["ligneId"]] in ("L-1", "L-2"):
            continue  # on ne touche pas aux trajets du jeu minimal (tests manuels)
        debut = datetime.fromisoformat(f"{t['date']}T{t['heureDebut']}")
        fin = datetime.fromisoformat(f"{t['date']}T{t['heureFin']}")
        if debut - timedelta(minutes=15) <= maintenant <= fin and t["statut"] in ("PLANIFIE", "EN_COURS"):
            if t["statut"] == "PLANIFIE":
                status, maj = api.call("POST", f"/api/trajets/{t['id']}/demarrer")
                if status == 200:
                    t = maj
            ouverts.append(t)
    if not ouverts:
        print("  aucun trajet ouvert en ce moment (service 05:30 – 22:00) : activité ignorée")
        return
    print(f"  {len(ouverts)} trajet(s) en cours")

    ventes, controles = 0, 0
    caisse = api.en_tant_que(caissiers[0][0], mdp)
    deja_verses = {s["receveurId"] for s in caisse.must("GET", "/api/services-receveur?statut=VERSE")}
    for n, (email, ctr) in enumerate(controleurs):
        receveur = api.en_tant_que(email, mdp)
        trajet = ouverts[n % len(ouverts)]
        status, service = receveur.call("GET", "/api/services-receveur/en-cours")
        if status == 404:
            if n == len(controleurs) - 1 and ctr["id"] in deja_verses:
                continue  # le service versé de démonstration existe déjà
            status, service = receveur.call("POST", "/api/services-receveur/ouvrir")
            if status != 201:
                print(f"  ! {email} : {message_de(service)}")
                continue
        if service.get("nombreVentes", 0) > 0:
            continue  # ce receveur a déjà vendu : on n'en rajoute pas à chaque exécution
        for _ in range(rng.randint(5, 15)):
            corps = {"affectationId": trajet["id"]}
            if rng.random() < 0.3:
                corps["passagerId"] = rng.choice(passagers)["id"]
            status, _ = receveur.call("POST", "/api/billets/acheter", corps)
            ventes += status == 201
        for code in rng.sample(abonnes, min(len(abonnes), rng.randint(1, 4))):
            status, _ = receveur.call("POST", f"/api/titres-transport/controler/{code}?affectationId={trajet['id']}")
            controles += status == 200

        # Dernier receveur : service clôturé et versé avec un écart (alimente les rapports de caisse)
        if n == len(controleurs) - 1 and ctr["id"] not in deja_verses:
            cloture = receveur.must("POST", f"/api/services-receveur/{service['id']}/cloturer")
            remis = max(0, cloture["montantEncaisse"] - 100)
            caisse.must("POST", f"/api/services-receveur/{service['id']}/versement",
                        {"montantRemis": remis, "commentaire": "Monnaie manquante (données de démonstration)"})
            print(f"  + service de {email} clôturé et versé (écart -100 FCFA)")
    print(f"  {ventes} billet(s) vendu(s), {controles} abonné(s) contrôlé(s)")

    # Une panne en route, si aucune aujourd'hui
    trajets = api.must("GET", f"/api/trajets?date={date.today().isoformat()}&aVenir=false")
    if not any(t["statut"] == "INTERROMPU" for t in trajets):
        en_cours = [t for t in ouverts if t["statut"] == "EN_COURS"]
        if en_cours:
            t = en_cours[-1]
            status, payload = api.call("POST", f"/api/trajets/{t['id']}/interrompre",
                                       {"description": "Panne moteur (données de démonstration)"})
            if status == 200:
                print(f"  + panne : trajet {numeros[t['ligneId']]} de {t['heureDebut'][:5]} interrompu "
                      f"(bus {t.get('immatriculation')} en panne)")
            else:
                print(f"  ! panne non créée : {message_de(payload)}")


# ------------------------------------------------------------------------ Main


def main():
    p = argparse.ArgumentParser(description="Remplit la base MaliTrans avec des données de test (via l'API).")
    p.add_argument("--url", default="http://localhost:8080", help="URL du backend (défaut : http://localhost:8080)")
    p.add_argument("--admin-email", default="admin@malitrans.ml")
    p.add_argument("--admin-password", default="Admin123!")
    p.add_argument("--mot-de-passe", default="Secret123!", help="mot de passe des comptes créés")
    p.add_argument("--volume", action="store_true", help="réseau complet, personnel, passagers et activité du jour")
    p.add_argument("--jours", type=int, default=7, help="avec --volume : jours de trajets planifiés après aujourd'hui")
    args = p.parse_args()

    api = Api(args.url)
    api.login(args.admin_email, args.admin_password)
    debut = datetime.now()
    jeu_minimal(api, args.mot_de_passe)
    if args.volume:
        jeu_volume(api, args.mot_de_passe, max(0, args.jours))
    print(f"\nTerminé en {(datetime.now() - debut).seconds} s. Mot de passe des comptes créés : {args.mot_de_passe}")
    print("Comptes : controleur@ · caissier@ · passager@malitrans.ml"
          + (" · controleur01..06@ · caissier01..03@malitrans.ml" if args.volume else ""))


if __name__ == "__main__":
    main()
