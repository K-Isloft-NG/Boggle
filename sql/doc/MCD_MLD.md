# SAÉ Boggle · Module L2 (R3.07) · MCD et MLD

> Conception de la base PostgreSQL de la plateforme Boggle.
> Statut : **v3** (22/12/2026). Base du script `sql/02_schema_boggle.sql`.

## Historique des versions

| Version | Date | Changements |
|---|---|---|
| v1 | 16/10/2026 | Première proposition |
| v2 | 16/10/2026 | Retrait de tout élément relevant du module Dev Web (L3), qui n'a pas encore publié de consignes : tables `salon` et `message`, colonnes `email` et `mot_de_passe_hash`, limite de joueurs par salon. Prise en compte des précisions orales de M. Louvet. Clés primaires en `SERIAL` (notion vue en cours) |
| v3 | 22/12/2026 | MCD et MLD dessinés dans Looping (formalisme Merise), table de correspondance avec les noms de la base ; colonne `date_creation` de l'utilisateur alignée sur la table ; mise à jour du texte avec l'état final du module (colonne `est_actif`, points ouverts, références aux scripts) |

## Règle de périmètre

> Le modèle ne couvre que les données décrites dans les consignes du module et dans l'interface du moteur de jeu.
> Les salons et le chat relèvent du travail de groupe et ne figurent pas dans ce modèle.

Sources utilisées : consignes L2, précisions orales de M. Louvet, interface du moteur de jeu (L1).

---

## 1. Analyse des besoins

| Besoin | Origine | Traitement en base |
|---|---|---|
| Données des utilisateurs | Consigne L2 | Relationnel |
| Données de partie : grille, résultats, scores, joueurs | Consigne L2 | **JSONB** (imposé) |
| Traçabilité des parties | Consigne L2 | JSONB détaillé : chaque proposition de mot horodatée, avec son chemin et son verdict |
| Interrogation via les opérateurs JSON PostgreSQL | Consigne L2 | `sql/04_requetes_json.sql` |
| Index adaptés aux données JSON | Consigne L2 | `sql/05_index.sql`, mesures dans `sql/05_mesures_index.sql` |
| Procédure stockée d'affichage d'une partie | Consigne L2 | Fonction `afficher_partie` (`sql/06_fonctions.sql`) |
| Procédures stockées (objectif du module) | Précision orale de M. Louvet | Fonctions de `sql/06_fonctions.sql` : logique métier en SQL lorsque c'est pertinent ou requis, sans migrer tout le moteur C |
| Dictionnaire utilisé pour valider les mots | Interface moteur L1 | Relationnel (table `dictionnaire`) |

### Règles de gestion

- **RG1** Un utilisateur est identifié par un pseudo unique.
- **RG2** Un utilisateur n'est jamais supprimé physiquement : il est désactivé, afin de ne pas casser l'historique des parties (traçabilité).
- **RG3** Une partie réunit au moins un joueur ; un utilisateur peut participer à plusieurs parties.
- **RG4** Une partie est validée avec un et un seul dictionnaire ; un dictionnaire sert à plusieurs parties.
- **RG5** Une partie passe par les statuts `en_attente`, `en_cours`, `terminee` ou `annulee`.
- **RG6** Les paramètres de la grille respectent l'interface du moteur : dimensions lignes × colonnes, cases pouvant contenir plusieurs lettres (`QU`), taille minimale des mots.

---

## 2. MCD (Merise)

### Entités

```
ENTITÉ Utilisateur   (id_utilisateur, pseudo, email, mot_de_passe_hash, date_creation, est_actif)
ENTITÉ Partie        (id_partie, statut, date_creation, date_debut, date_fin, donnees)
ENTITÉ Dictionnaire  (id_dictionnaire, code_langue, libelle, version, nb_mots)
```

### Associations et cardinalités

```
Utilisateur  (0,N) ─── PARTICIPER ─── (1,N) Partie      [date_rejoint]
Dictionnaire (0,N) ─── VALIDER ────── (1,1) Partie
```

### Vérification des cardinalités (lecture dans les deux sens)

| Association | Sens 1 | Sens 2 |
|---|---|---|
| PARTICIPER | Un utilisateur participe à 0 à N parties | Une partie a 1 à N joueurs |
| VALIDER | Un dictionnaire valide 0 à N parties | Une partie utilise exactement 1 dictionnaire |

### Diagramme

Le MCD est dessiné au formalisme Merise avec le logiciel Looping. Le fichier source est `MCD_Boggle_L2.loo`.

![MCD au formalisme Merise](MCD_Boggle_L2.jpg)

Correspondance entre les noms du schéma et les tables PostgreSQL :

| Schéma (Looping) | Table PostgreSQL | Remarque |
|---|---|---|
| Utilisateur | `php_utilisateurs` | table du module Dev Web, colonne `id_utilisateur` = `id` |
| Partie | `boggle.partie` | `donnees` est de type `JSONB` (Looping ne propose pas ce type) |
| Dictionnaire | `boggle.dictionnaire` | |
| Participer | `boggle.participation` | association de cardinalités (0,N) et (1,N), avec l'attribut `date_rejoint` |
| Valider | clé étrangère `partie.id_dictionnaire` | association (0,N) et (1,1) : pas de table propre |

---

## 3. Passage MCD → MLD

Règles appliquées :

- **R1** Chaque entité devient une relation ; son identifiant devient la clé primaire.
- **R2** Association (x,N)─(1,1) : la clé primaire du côté N migre comme clé étrangère `NOT NULL` du côté (1,1). S'applique à VALIDER → `partie.id_dictionnaire`.
- **R3** Association (x,N)─(x,N) : création d'une relation d'association dont la clé primaire est la concaténation des deux clés ; ses attributs propres la suivent. S'applique à PARTICIPER → `participation`.

### MLD

Looping déduit le MLD suivant du MCD (clés primaires soulignées, clés étrangères en bleu) :

![MLD déduit du MCD](MLD_Boggle_L2.jpg)

Écriture textuelle avec les noms des tables de la base. Notation : clé étrangère préfixée par `#` ; clés primaires listées sous le schéma.

```
php_utilisateurs (id, pseudo, email, mot_de_passe_hash, date_creation, est_actif)
dictionnaire  (id_dictionnaire, code_langue, libelle, version, nb_mots)
partie        (id_partie, statut, date_creation, date_debut, date_fin, donnees,
               #id_dictionnaire)
participation (#id_partie, #id_utilisateur, date_rejoint)
```

Clés primaires : `php_utilisateurs.id`, `id_dictionnaire`, `id_partie`, `(id_partie, id_utilisateur)`.

**Table unique des utilisateurs (décision du 11/11/2026).** L'entité Utilisateur est implémentée par la table `php_utilisateurs` du module L3, déjà utilisée par le serveur PHP pour l'inscription et la connexion (`sql/01_schema.sql`). Le module L2 ne crée pas de seconde table d'utilisateurs : `participation.id_utilisateur` référence `php_utilisateurs.id`. La colonne `est_actif` (RG2) a été ajoutée par le module L3.

| Clé étrangère | Référence | Comportement à la suppression |
|---|---|---|
| `partie.id_dictionnaire` | `dictionnaire.id_dictionnaire` | `RESTRICT` : sans son dictionnaire, une partie n'est plus vérifiable |
| `participation.id_partie` | `partie.id_partie` | `CASCADE` : la participation n'a pas de sens sans sa partie |
| `participation.id_utilisateur` | `php_utilisateurs.id` (table du module L3) | `RESTRICT` : RG2, on désactive, on ne supprime pas |

---

## 4. Dictionnaire de données

Convention : tables et colonnes en `snake_case`, au singulier, dans un schéma dédié `boggle`. Exception : `php_utilisateurs`, qui appartient au module L3 et suit ses propres conventions (schéma par défaut, préfixe `php_`).

| Table | Colonne | Type PostgreSQL | Contraintes |
|---|---|---|---|
| php_utilisateurs (L3) | id | `SERIAL` | PK |
| | pseudo | `VARCHAR(30)` | NOT NULL, UNIQUE |
| | email | `VARCHAR(254)` | NOT NULL, UNIQUE |
| | mot_de_passe_hash | `VARCHAR(255)` | NOT NULL |
| | date_creation | `TIMESTAMP` | NOT NULL, DEFAULT `NOW()` |
| | est_actif | `BOOLEAN` | NOT NULL, DEFAULT `TRUE` (RG2) |
| dictionnaire | id_dictionnaire | `SERIAL` | PK |
| | code_langue | `CHAR(2)` | NOT NULL, CHECK (2 lettres minuscules) |
| | libelle | `VARCHAR(100)` | NOT NULL |
| | version | `VARCHAR(20)` | NOT NULL ; UNIQUE (code_langue, version) |
| | nb_mots | `INTEGER` | CHECK (nb_mots > 0) |
| partie | id_partie | `SERIAL` | PK |
| | statut | `VARCHAR(12)` | NOT NULL, DEFAULT `en_attente`, CHECK (liste RG5) |
| | date_creation | `TIMESTAMPTZ` | NOT NULL, DEFAULT `now()` |
| | date_debut | `TIMESTAMPTZ` | CHECK (date_debut >= date_creation) |
| | date_fin | `TIMESTAMPTZ` | CHECK (date_fin >= date_debut) |
| | donnees | `JSONB` | NOT NULL, CHECK de structure (section 5) |
| | id_dictionnaire | `INTEGER` | NOT NULL, FK |
| participation | id_partie | `INTEGER` | PK, FK |
| | id_utilisateur | `INTEGER` | PK, FK |
| | date_rejoint | `TIMESTAMPTZ` | NOT NULL, DEFAULT `now()` |

Choix de types :

- `SERIAL` pour les clés primaires : entier auto-incrémenté (séquence PostgreSQL), conformément au cours de BUT1.
- `TIMESTAMPTZ` plutôt que `TIMESTAMP` : les dates sont stockées avec leur fuseau, sans ambiguïté.

---

## 5. Structure de la colonne `partie.donnees` (JSONB)

La structure reprend **exactement** les formats de l'interface du moteur C (L1).

```json
{
  "version_format": 1,
  "config": {
    "lignes": 4,
    "colonnes": 4,
    "duree_s": 180,
    "taille_min_mot": 3,
    "politique_score": "classique"
  },
  "grille": ["G","A","I","R","R","U","V","E","QU","E","O","T","A","S","M","J"],
  "solutions": ["OUI", "VIE", "VIRE"],
  "joueurs": [
    {
      "id_utilisateur": 12,
      "score": 1,
      "propositions": [
        { "mot": "OUI",  "chemin": [10, 5, 2], "t_ms": 12400, "valide": true,  "points": 1, "motif_rejet": null },
        { "mot": "TOIT", "chemin": null,       "t_ms": 30150, "valide": false, "points": 0, "motif_rejet": "absent_grille" }
      ]
    }
  ],
  "resultat": {
    "classement": [ { "id_utilisateur": 12, "rang": 1, "score": 1 } ]
  }
}
```

| Clé | Correspondance moteur L1 | Rôle |
|---|---|---|
| `config.lignes`, `config.colonnes` | hauteur/largeur de `grid_build`, `grid_path`, `solve` | Rejouer la partie à l'identique |
| `config.taille_min_mot` | taille minimum de `solve` | Règle appliquée lors de cette partie |
| `config.politique_score` | choix de l'exécutable `score` | Le sujet prévoit plusieurs politiques |
| `grille` | sortie de `grid_build`, lue ligne par ligne | Tableau de chaînes : une case contient une ou deux lettres (par exemple `"QU"`) |
| `solutions` | sortie de `solve` | Mots manqués, taux de réussite |
| `propositions[].chemin` | sortie de `grid_path` (indices de cases, base 0) | Surligner le mot sur la grille |
| `propositions[].motif_rejet` | codes retour de `grid_path` / `dictionnary_lookup` | `absent_grille`, `absent_dictionnaire`, `trop_court`, `doublon` |
| `propositions[].t_ms` | horodatage relatif au début de partie | **Traçabilité** : rejouer la chronologie |

Garanties posées dès le DDL (contraintes `CHECK` écrites avec les opérateurs JSON) :

- `donnees` est un objet contenant les clés `version_format`, `config`, `grille`, `joueurs` ;
- `grille` est un tableau dont la taille vaut exactement `lignes × colonnes` ;
- `joueurs` est un tableau.

Le contrôle fin (cohérence des scores, des chemins, des joueurs avec `participation`) relève de la logique métier : il est fait par la fonction `controler_partie` (`sql/06_fonctions.sql`).

Choix de conception :

- **Les propositions rejetées sont conservées** : c'est ce qui rend la partie réellement traçable.
- **Le pseudo n'est pas copié dans le JSON**, seulement `id_utilisateur` : on l'obtient par jointure, il reste donc toujours à jour.
- **`version_format`** : si la structure évolue, les anciennes parties restent lisibles.

---

## 6. Justification des choix structurants

### 6.1 Modèle hybride relationnel + JSONB

| Données | Choix | Raison |
|---|---|---|
| Utilisateurs, dictionnaires | Relationnel | Unicité, clés étrangères, contraintes `CHECK` |
| Contenu d'une partie | JSONB | Imposé ; structure imbriquée (joueurs → propositions → chemin) ; lue en bloc |
| Lien joueur ↔ partie | Relationnel **et** JSON | Voir 6.2 |

`JSONB` plutôt que `JSON` : format binaire indexable (GIN) et plus rapide à interroger. Une partie est écrite peu souvent et lue souvent : le compromis est favorable.

### 6.2 Dénormalisation de `participation`

La liste des joueurs d'une partie est stockée deux fois : dans la table `participation` et dans `donnees->'joueurs'`. C'est une dénormalisation. Elle est justifiée ci-dessous en suivant trois questions : est-elle justifiée, peut-on faire autrement, pourquoi cette approche.

**Ce qui est dupliqué, et seulement cela.** Seul le couple (partie, joueur) existe aux deux endroits. Le score et les propositions n'existent que dans le JSON, et `date_rejoint` n'existe que dans `participation`.

**Est-elle justifiée ?** Oui, car `participation` apporte quatre garanties que le JSON ne peut pas donner :

1. Intégrité référentielle : un `id_utilisateur` écrit dans le JSON n'est contrôlé par aucune clé étrangère. Dans `participation`, il doit exister dans `php_utilisateurs`.
2. Comportement à la suppression : `RESTRICT` vers `php_utilisateurs` empêche de supprimer un joueur qui a joué (RG2), `CASCADE` vers `partie` supprime les participations avec la partie. Un identifiant dans le JSON resterait orphelin.
3. Unicité : la clé primaire (`id_partie`, `id_utilisateur`) interdit qu'un joueur apparaisse deux fois dans la même partie. Un tableau JSON accepte les doublons.
4. Requête fréquente simple : « les parties d'un joueur » (liste des parties sur le site) est une jointure sur une clé, servie par un index B-tree classique.

**Ce que cela coûte.** La même information est à deux endroits, donc les deux peuvent devenir incohérents : un joueur présent dans `participation` mais absent du JSON, ou l'inverse. Ce risque est traité par la fonction de contrôle de cohérence `controler_partie`, qui compare les deux listes pour une partie.

**Peut-on faire autrement ?** Deux alternatives ont été étudiées.

| Alternative | Avantage | Inconvénient | Verdict |
|---|---|---|---|
| A. Tout dans le JSON, pas de table `participation` | Une seule source, aucune incohérence possible | Aucune clé étrangère, pas d'unicité, identifiants orphelins après suppression ; la recherche des parties d'un joueur passe par `donnees -> 'joueurs' @> '[{"id_utilisateur": 12}]'` et un index GIN | Écartée : on perd l'intégrité |
| B. Tout en relationnel (tables `joueur_partie`, `proposition`) | Schéma en 3NF, aucune redondance | Contraire à la consigne (données de partie en JSON) ; perd l'intérêt d'interroger des sous-champs JSON imbriqués | Écartée : non conforme à la consigne |

**Pourquoi cette approche.** Le modèle hybride garde le meilleur des deux : l'intégrité du relationnel pour le lien joueur-partie, et la souplesse du JSON pour le détail d'une partie, lue en bloc. La redondance est limitée à des identifiants et elle est contrôlée.

L'alternative A est tout de même écrite (opérateur `@>`, `sql/04_requetes_json.sql`) et comparée à la jointure avec `EXPLAIN ANALYZE` dans `sql/05_mesures_index.sql`. Cela permet de défendre le choix avec une mesure, et pas seulement avec un argument.

### 6.3 Normalisation

- `php_utilisateurs` (L3), `dictionnaire`, `participation` sont en **3NF**.
- `partie.donnees` n'est volontairement pas en 1NF : dénormalisation justifiée par la consigne et par l'usage.

---

## 7. Points ouverts et décisions

| # | Point | Statut |
|---|---|---|
| 1 | Éléments liés au module Dev Web (salons, chat, authentification) | **Résolu** : l'authentification est faite par le module Dev Web dans `php_utilisateurs` ; les salons et le chat relèvent du travail de groupe |
| 2 | Chemin des mots fourni par le moteur | **Résolu** : `grid_path` renvoie le chemin (indices de cases, base 0, lecture ligne par ligne). `solve` ne renvoie que les mots |
| 3 | Procédure stockée ou fonction | **Résolu** : seule une fonction `RETURNS TABLE` s'appelle par un simple `SELECT`, comme le demande la consigne ; M. Louvet n'impose pas de langage (voir point 4) |
| 4 | Affichage via un `SELECT` | **Résolu** : pas de langage imposé ; les cinq routines sont des fonctions écrites en SQL pur (`LANGUAGE sql`), sans PL/pgSQL |
| 5 | Logique métier en SQL | **Clarifié** : la remarque de M. Louvet décrit ce que permet une procédure stockée (déplacer en SQL de la logique qu'on aurait écrite en C, bénéficier du cache SQL). Ce n'est pas une obligation de tout migrer : on ne passe en SQL que ce qui est pertinent ou requis. Toute logique migrée en SQL est supprimée du C (pas de doublon) |
| 6 | Exécutable `score` du moteur C | **Résolu** (11/11) : le calcul du score reste dans le moteur C. Le SQL stocke, affiche, classe et contrôle la cohérence |
| 7 | Table des utilisateurs | **Résolu** (11/11) : une seule table, `php_utilisateurs` (L3). Le L2 supprime sa table `utilisateur` ; `participation` pointe vers `php_utilisateurs` |
