#!/usr/bin/env python3
"""
Jeu de données de développement MaliTrans (via l'API admin, backend démarré).

    python3 scripts/seed_dev.py [--url http://localhost:8080]

Crée (ou réutilise s'ils existent déjà) :
  - un contrôleur   controleur@malitrans.ml / Secret123!
  - un caissier     caissier@malitrans.ml   / Secret123!
  - deux chauffeurs, deux lignes, deux bus
  - une offre d'abonnement active
  - un passager     passager@malitrans.ml   / Secret123!  avec un abonnement actif
  - des trajets du jour : un trajet ouvert maintenant (vente possible) + un plus tard,
    sur chaque ligne (seulement si la ligne n'a encore aucun trajet aujourd'hui).

Relançable sans risque : rien n'est créé en double.
"""
import argparse
import json
import sys
import urllib.error
import urllib.request
from datetime import datetime, timedelta

MDP = "Secret123!"


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")
        self.token = None

    def call(self, method, path, body=None, ok=(200, 201, 204)):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if self.token:
            req.add_header("Authorization", "Bearer " + self.token)
        try:
            with urllib.request.urlopen(req) as r:
                raw = r.read()
                return r.status, (json.loads(raw) if raw else None)
        except urllib.error.HTTPError as e:
            raw = e.read()
            try:
                payload = json.loads(raw)
            except ValueError:
                payload = raw.decode(errors="replace")
            return e.code, payload

    def must(self, method, path, body=None):
        status, payload = self.call(method, path, body)
        if status not in (200, 201, 204):
            sys.exit(f"ÉCHEC {method} {path} -> {status} : {payload}")
        return payload

    def login(self, email, mdp):
        self.token = self.must("POST", "/api/auth/connexion", {"email": email, "motDePasse": mdp})["token"]


def trouver(liste, cle, valeur):
    return next((x for x in liste if str(x.get(cle, "")).lower() == str(valeur).lower()), None)


def employe(api, type_, email, corps):
    existant = trouver(api.must("GET", f"/api/admin/employes/{type_}"), "email", email)
    if existant:
        return existant, False
    return api.must("POST", f"/api/admin/employes/{type_}", {"email": email, "motDePasse": MDP, **corps}), True


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--url", default="http://localhost:8080")
    api = Api(p.parse_args().url)
    api.login("admin@malitrans.ml", "Admin123!")

    def log(quoi, obj, cree):
        print(f"  {'+ créé   ' if cree else '= existant'} {quoi} (id {obj['id']})")

    print("Employés")
    ctr, c = employe(api, "controleurs", "controleur@malitrans.ml", {
        "nom": "Coulibaly", "prenom": "Seydou", "telephone": "+22370000010",
        "matricule": "CTR-001", "zone": "Bamako Centre"})
    log("contrôleur controleur@malitrans.ml", ctr, c)
    cai, c = employe(api, "caissiers", "caissier@malitrans.ml", {
        "nom": "Sangaré", "prenom": "Fatou", "telephone": "+22370000011",
        "matricule": "CAI-001", "salaire": 120000, "caisseId": "CAISSE-01", "zone": "Bamako Centre"})
    log("caissier caissier@malitrans.ml", cai, c)
    chauffeurs = []
    for i, (prenom, nom) in enumerate([("Moussa", "Keita"), ("Awa", "Diarra")], start=1):
        ch, c = employe(api, "chauffeurs", f"chauffeur{i}@malitrans.ml", {
            "nom": nom, "prenom": prenom, "telephone": f"+2237000002{i}",
            "matricule": f"CHF-00{i}", "salaire": 150000, "numeroPermis": f"PERM-00{i}",
            "categoriePermis": "D", "dateExpirationPermis": "2032-01-01"})
        log(f"chauffeur chauffeur{i}@malitrans.ml", ch, c)
        chauffeurs.append(ch)

    print("Réseau et flotte")
    lignes = []
    lignes_existantes = api.must("GET", "/api/admin/lignes")
    for numero, nom, tarif, couleur in [("L-1", "Kalaban - Centre", 250, "#1F6FEB"),
                                        ("L-2", "Banankabougou - ACI 2000", 300, "#E8590C")]:
        ligne = trouver(lignes_existantes, "numero", numero)
        cree = ligne is None
        if cree:
            ligne = api.must("POST", "/api/admin/lignes",
                             {"numero": numero, "nom": nom, "tarif": tarif, "couleur": couleur, "distance": 12.5})
        log(f"ligne {numero}", ligne, cree)
        lignes.append(ligne)

    # Arrêts (seulement si la ligne n'en a aucun)
    arrets_par_ligne = {
        "L-1": [("Kalaban Coura", "Kalaban Coura", "Commune V"), ("Baco Djicoroni", "Baco Djicoroni", "Commune V"),
                ("Pont des Martyrs", "Badalabougou", "Commune V"), ("Grand Marché", "Centre-ville", "Commune III")],
        "L-2": [("Banankabougou", "Banankabougou", "Commune VI"), ("Faladié", "Faladié", "Commune VI"),
                ("Tour de l'Afrique", "Badalabougou", "Commune V"), ("ACI 2000", "Hamdallaye", "Commune IV")],
    }
    for ligne in lignes:
        if api.must("GET", f"/api/lignes/{ligne['id']}").get("arrets"):
            continue
        for ordre, (nom, quartier, commune) in enumerate(arrets_par_ligne.get(ligne["numero"], []), start=1):
            api.must("POST", f"/api/admin/lignes/{ligne['id']}/arrets",
                     {"nom": nom, "ordre": ordre, "quartier": quartier, "commune": commune})
        print(f"  + créé    arrêts de {ligne['numero']}")

    bus = []
    vehicules = api.must("GET", "/api/admin/vehicules")
    for i in (1, 2):
        immat = f"BKO-{1000 + i}-ML"
        v = trouver(vehicules, "immatriculation", immat)
        cree = v is None
        if cree:
            v = api.must("POST", "/api/admin/vehicules", {
                "numeroBus": f"B-{i:02d}", "immatriculation": immat, "marque": "Tata", "modele": "LP 909",
                "annee": 2024, "capaciteAssise": 32, "capaciteDebout": 28, "etat": "EN_SERVICE", "gpsActif": True})
        log(f"bus {immat}", v, cree)
        bus.append(v)

    print("Trajets du jour")
    maintenant = datetime.now().replace(second=0, microsecond=0)
    aujourdhui = maintenant.date().isoformat()
    fin_journee = maintenant.replace(hour=23, minute=59)
    creneaux = [(maintenant - timedelta(minutes=5), maintenant + timedelta(hours=2)),
                (maintenant + timedelta(hours=2, minutes=15), maintenant + timedelta(hours=4))]
    for ligne, chauffeur, vehicule in zip(lignes, chauffeurs, bus):
        deja = api.must("GET", f"/api/trajets?ligneId={ligne['id']}&date={aujourdhui}&aVenir=false")
        if deja:
            print(f"  = existant {len(deja)} trajet(s) aujourd'hui sur {ligne['numero']}")
            continue
        for debut, fin in creneaux:
            if debut.date() != maintenant.date() or fin > fin_journee:
                print(f"  ! créneau {debut:%H:%M}-{fin:%H:%M} ignoré (déborde sur demain)")
                continue
            t = api.must("POST", "/api/admin/affectations", {
                "date": aujourdhui, "heureDebut": f"{debut:%H:%M}", "heureFin": f"{fin:%H:%M}",
                "chauffeurId": chauffeur["id"], "vehiculeId": vehicule["id"], "ligneId": ligne["id"]})
            print(f"  + créé    trajet {ligne['numero']} {debut:%H:%M}-{fin:%H:%M} (id {t['id']})")

    print("Abonnement")
    offres = api.must("GET", "/api/configurations-abonnement")
    offre = next((o for o in offres if o.get("actif")), None)
    cree = offre is None
    if cree:
        offre = api.must("POST", "/api/configurations-abonnement",
                         {"libelle": "Pass mensuel", "prix": 5000, "dureeJours": 30, "actif": True})
    log("offre active", offre, cree)

    status, passager = api.call("POST", "/api/auth/passagers/inscription", {
        "email": "passager@malitrans.ml", "motDePasse": MDP, "nom": "Traoré", "prenom": "Awa",
        "telephone": "+22370000030"})
    if status in (200, 201):
        log("passager passager@malitrans.ml", passager, True)
    else:
        page = api.must("GET", "/api/auth/passagers?taille=100")
        passager = trouver(page["contenu"], "email", "passager@malitrans.ml")
        if not passager:
            sys.exit(f"Passager introuvable : {status} {passager}")
        log("passager passager@malitrans.ml", passager, False)

    titres = api.must("GET", f"/api/titres-transport/passager/{passager['id']}")
    actif = next((t for t in titres if t.get("valideActuellement")), None)
    if actif is None:
        api.login("caissier@malitrans.ml", MDP)
        actif = api.must("POST", "/api/titres-transport/souscrire", {"passagerId": passager["id"]})
        print(f"  + créé    abonnement {actif['codeTitre']}")
    else:
        print(f"  = existant abonnement {actif['codeTitre']}")

    print("\nComptes : controleur@ / caissier@ / passager@malitrans.ml — mot de passe", MDP)


if __name__ == "__main__":
    main()
