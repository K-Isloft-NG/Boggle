# Documentation du module L2 : base de données PostgreSQL de la plateforme Boggle

SAÉ Boggle · BUT2 Informatique · Ressource R3.07 SQL et programmation · Enseignant : M. Christophe Louvet

Version finale du 16/12/2026. Les scripts cités se trouvent dans le dossier `sql/` du dépôt. Le mode d'emploi court est dans `sql/README.md`. Ce document et les deux documents qu'il cite (`MCD_MLD.md`, `CONTRAT_INTERFACE_L2.md`) sont dans `sql/doc/`.

## Sommaire

1. Rôle de la base dans la plateforme
2. Conception : modèle hybride relationnel et JSONB
3. Le schéma `boggle`
4. Les données : jeu de test et jeu de volume
5. Interroger le JSON avec les opérateurs PostgreSQL
6. Les index
7. Fonctions stockées
8. Rejouer l'ensemble
9. Limites et suites
10. Questions probables du jury

---

## 1. Rôle de la base dans la plateforme

La plateforme Boggle est découpée en modules. La base de données PostgreSQL doit conserver :

- les utilisateurs ;
- les parties : grille, joueurs, mots proposés, scores, résultat, avec assez de détail pour retracer une partie (traçabilité).

La consigne impose deux choses : les données de partie sont stockées au format JSON/JSONB et interrogées avec les opérateurs JSON de PostgreSQL ; des index adaptés sont posés sur ces données. Elle demande aussi une procédure stockée qui affiche une partie avec un simple `SELECT`.

Répartition des tâches entre les modules (détail dans `CONTRAT_INTERFACE_L2.md`) :

| Tâche | Module |
|---|---|
| Construire la grille, valider un mot, calculer les points | Moteur en C |
| Conduire la partie et assembler le JSON | Serveur PHP |
| Stocker, relire, afficher, classer, contrôler | Base de données (ce module) |
| Fournir les dictionnaires et enregistrer leur ligne en base | Module Java |

Principe retenu : le calcul des points reste dans le moteur C. La base ne calcule aucun point, elle stocke, affiche, classe et vérifie la cohérence de ce que le moteur et le serveur lui envoient.

---

## 2. Conception : modèle hybride relationnel et JSONB

### 2.1 Ce qui est relationnel, ce qui est en JSONB

| Donnée | Stockage | Raison |
|---|---|---|
| Utilisateurs, dictionnaires | Tables relationnelles | Unicité, clés étrangères, contraintes |
| Détail d'une partie (grille, joueurs, propositions, résultat) | Colonne `JSONB` | Imposé par la consigne ; structure imbriquée (joueur, puis propositions, puis chemin) ; lue en bloc |
| Lien joueur et partie | Table `participation` et JSON | Voir 2.3 |

`JSONB` est préféré à `JSON` : le format est binaire, il peut être indexé (GIN) et il est plus rapide à interroger. Une partie est écrite une fois et lue souvent, le compromis est favorable.

### 2.2 Modèle conceptuel et logique

Trois entités et une association porteuse d'attribut :

```
Utilisateur  (0,N) --- PARTICIPER --- (1,N) Partie     [date_rejoint]
Dictionnaire (0,N) --- VALIDER ------ (1,1) Partie
```

Passage au modèle logique :

- une entité devient une relation, son identifiant devient la clé primaire ;
- l'association VALIDER est de type (x,N) et (1,1) : la clé du côté N migre dans la table `partie` (`id_dictionnaire`, non nul) ;
- l'association PARTICIPER est de type (x,N) et (x,N) : elle devient la table `participation`, dont la clé primaire est le couple (`id_partie`, `id_utilisateur`).

```
php_utilisateurs (id, pseudo, email, mot_de_passe_hash, date_creation, est_actif)
dictionnaire     (id_dictionnaire, code_langue, libelle, version, nb_mots)
partie           (id_partie, statut, date_creation, date_debut, date_fin, donnees, #id_dictionnaire)
participation    (#id_partie, #id_utilisateur, date_rejoint)
```

La version détaillée (règles de gestion RG1 à RG6, dictionnaire de données, historique des versions) est dans `sql/doc/MCD_MLD.md`.

**Une seule table d'utilisateurs.** Le serveur PHP possède déjà la table `php_utilisateurs` pour l'inscription et la connexion. Le module de base de données ne crée pas une seconde table : `participation.id_utilisateur` référence directement `php_utilisateurs.id`. Cela évite deux sources pour la même information. La colonne `est_actif` a été ajoutée à cette table : un utilisateur qui a joué n'est jamais supprimé, il est désactivé, pour ne pas casser l'historique des parties (règle RG2).

### 2.3 Pourquoi la table `participation` existe alors que le JSON contient déjà les joueurs

La liste des joueurs d'une partie est stockée deux fois : dans `participation` et dans `donnees -> 'joueurs'`. C'est une dénormalisation volontaire, limitée aux identifiants. Le score et les propositions n'existent que dans le JSON, la date d'arrivée dans la partie (`date_rejoint`) n'existe que dans `participation`.

`participation` apporte ce que le JSON ne peut pas garantir :

1. **Intégrité référentielle.** Un `id_utilisateur` écrit dans le JSON n'est vérifié par aucune clé étrangère. Dans `participation`, il doit exister dans `php_utilisateurs`.
2. **Comportement à la suppression.** `RESTRICT` interdit de supprimer un joueur qui a joué ; `CASCADE` supprime les participations avec leur partie.
3. **Unicité.** La clé primaire (`id_partie`, `id_utilisateur`) interdit qu'un joueur figure deux fois dans la même partie. Un tableau JSON accepte les doublons.
4. **Requête fréquente et simple.** « Les parties d'un joueur » est une jointure sur une clé, servie par un index B-tree classique.

Le coût est un risque d'incohérence entre les deux listes. Il est traité par un contrôle de cohérence dans une fonction stockée (partie 7).

Deux alternatives ont été écartées :

| Alternative | Pourquoi écartée |
|---|---|
| Tout dans le JSON, sans table `participation` | Plus de clé étrangère, plus d'unicité, identifiants orphelins après suppression |
| Tout en relationnel (tables de joueurs et de propositions) | Contraire à la consigne, qui demande les données de partie en JSON |

Ce choix est ensuite vérifié par une mesure (partie 6, requêtes M3 et M4).

### 2.4 Structure du JSON d'une partie

La structure reprend les formats de l'interface du moteur C.

```json
{
  "version_format": 1,
  "config": { "lignes": 4, "colonnes": 4, "duree_s": 180, "taille_min_mot": 3, "politique_score": "classique" },
  "grille": ["G","A","I","R","R","U","V","E","QU","E","O","T","A","S","M","J"],
  "solutions": ["OUI", "VIE", "VIRE"],
  "joueurs": [
    { "id_utilisateur": 12, "score": 1,
      "propositions": [
        { "mot": "OUI",  "chemin": [10, 5, 2], "t_ms": 12400, "valide": true,  "points": 1, "motif_rejet": null },
        { "mot": "TOIT", "chemin": null,       "t_ms": 30150, "valide": false, "points": 0, "motif_rejet": "absent_grille" }
      ] }
  ],
  "resultat": { "classement": [ { "id_utilisateur": 12, "rang": 1, "score": 1 } ] }
}
```

Choix de conception :

- la grille est un tableau de chaînes lu ligne par ligne : une case peut contenir deux lettres (`QU` est une seule case) ;
- le chemin d'un mot est la liste des indices de cases, en partant de 0, ligne par ligne ; il vaut `null` quand le mot n'est pas dans la grille ;
- les propositions rejetées sont conservées avec leur motif (`absent_grille`, `absent_dictionnaire`, `trop_court`, `doublon`) : c'est ce qui rend la partie traçable ;
- `t_ms` est le moment de la proposition en millisecondes depuis le début de la partie ;
- le pseudo n'est pas copié dans le JSON, seulement l'identifiant : le pseudo s'obtient par jointure et reste à jour ;
- `version_format` permet de faire évoluer la structure sans perdre la lecture des anciennes parties ;
- une clé facultative `abandon_t_ms` sur un joueur indique à quel moment il a quitté une partie à plusieurs (décision du 12/11/2026) ; elle ne sert ni au score ni au classement.

Les parties non terminées sont aussi enregistrées, pour garder la trace de toutes les parties jouées. Une partie abandonnée prend le statut `annulee`, avec sa date de début, une date de fin égale au moment de l'abandon et le JSON partiel.

---

## 3. Le schéma `boggle`

Fichier : `sql/02_schema_boggle.sql` (précédé de `sql/01_schema.sql`, qui crée les tables du serveur PHP, dont `php_utilisateurs`).

### 3.1 Choix généraux

- **Schéma dédié `boggle`.** Les objets du projet sont isolés du schéma `public`. Le script supprime puis recrée le schéma : on peut le rejouer sans risque pour d'autres objets, mais il est réservé au développement et ne doit jamais être lancé sur une base contenant des données réelles.
- **Contraintes nommées.** Préfixes `pk_`, `fk_`, `uq_`, `ck_`, `ix_`. Quand une contrainte est violée, le message d'erreur donne son nom : les tests peuvent vérifier que la bonne contrainte réagit.
- **`SERIAL`** pour les clés primaires, notion vue en cours.
- **`TIMESTAMPTZ`** pour les dates : l'instant est stocké avec son fuseau, sans ambiguïté.
- **Version cible PostgreSQL 13 ou supérieure.** Pas de syntaxe plus récente.

### 3.2 Les tables

| Table | Rôle | Clé primaire | Clés étrangères |
|---|---|---|---|
| `dictionnaire` | Dictionnaire utilisé pour valider les mots d'une partie | `id_dictionnaire` | aucune |
| `partie` | Une partie, avec son détail en `donnees` (JSONB) | `id_partie` | `id_dictionnaire`, `RESTRICT` |
| `participation` | Joueurs inscrits à une partie | (`id_partie`, `id_utilisateur`) | `id_partie` `CASCADE`, `id_utilisateur` vers `php_utilisateurs.id` `RESTRICT` |

Contraintes de `dictionnaire` : code de langue de deux lettres minuscules, couple (`code_langue`, `version`) unique, `nb_mots` strictement positif.

### 3.3 Cycle de vie d'une partie

Le statut est l'un de `en_attente`, `en_cours`, `terminee`, `annulee`. Les dates doivent rester cohérentes avec le statut, et la base le vérifie :

| Statut | `date_debut` | `date_fin` |
|---|---|---|
| `en_attente` | absente | absente |
| `en_cours` | obligatoire | absente |
| `terminee` | obligatoire | obligatoire |
| `annulee` | libre | libre |

En plus : `date_debut >= date_creation` et `date_fin >= date_debut`. Le statut `annulee` accepte des dates, ce qui permet d'enregistrer une partie commencée puis abandonnée.

### 3.4 Contrôle de structure du JSON

Trois contraintes `CHECK` écrites avec les opérateurs JSON :

- `ck_partie_donnees_cles` : `donnees` est un objet qui contient les clés `version_format`, `config`, `grille` et `joueurs` (opérateur `?&`) ;
- `ck_partie_donnees_joueurs_tableau` : `joueurs` est un tableau (`jsonb_typeof`) ;
- `ck_partie_donnees_grille` : la grille contient exactement `lignes` fois `colonnes` cases.

Point technique de la dernière contrainte : PostgreSQL ne garantit pas qu'un `AND` s'arrête dès qu'une condition est fausse. `jsonb_array_length` provoque une erreur sur une valeur qui n'est pas un tableau. L'expression est donc écrite avec `CASE WHEN`, qui garantit l'ordre d'évaluation : on vérifie d'abord les types, puis on calcule la longueur.

Le contrôle fin (scores cohérents avec les points, chemins valides, joueurs identiques à ceux de `participation`) ne peut pas s'écrire simplement dans un `CHECK`. Il est confié à une fonction de contrôle (partie 7).

### 3.5 Index posés dès le schéma

La clé primaire de `participation` indexe déjà la recherche par partie. `ix_participation_utilisateur` couvre la recherche inverse (les parties d'un joueur). Les index sur le JSON sont traités à la partie 6.

### 3.6 Tests du schéma

Fichier : `sql/tests/02_tests_schema_boggle.sql`. Il insère un jeu valide puis provoque 15 erreurs attendues, une par règle : code de langue invalide, dictionnaire en double, statut inconnu, partie terminée sans date de fin, partie en attente déjà commencée, fin avant début, JSON sans clé `grille`, grille de 15 cases pour du 4 x 4, `joueurs` qui n'est pas un tableau, racine qui n'est pas un objet, dictionnaire inexistant, joueur inexistant, participation en double, suppression d'un joueur ayant joué, suppression d'un dictionnaire utilisé. Chaque test annonce le nom de la contrainte attendue. Un dernier test vérifie la cascade : après suppression d'une partie, il reste 0 participation.

Les tests utilisent des identifiants explicites (8001 et plus) et peuvent être rejoués à volonté : deux passages de suite donnent les mêmes 15 erreurs.

---

## 4. Les données : jeu de test et jeu de volume

Deux jeux de données répondent à deux besoins différents. Ils sont séparés par des plages d'identifiants, ce qui permet de supprimer l'un sans toucher à l'autre ni aux vraies données.

| Jeu | Identifiants | Usage | Script |
|---|---|---|---|
| Tests du schéma | 8001 et plus | Provoquer des erreurs attendues | `sql/tests/02_tests_schema_boggle.sql` |
| Jeu de test | 9001 à 9999 | Vérifier le sens des requêtes et des fonctions : petit, écrit à la main, résultats prévus à l'avance | `sql/03_donnees_test.sql` |
| Jeu de volume | 100001 et plus | Mesurer les index : grand, généré | `sql/05_donnees_volume.sql` |

Chaque script de chargement commence par supprimer uniquement les lignes de sa propre plage, puis les recrée. Il peut donc être rejoué. Aucun des deux jeux n'est destiné à une base de production.

### 4.1 Le jeu de test

Contenu : 5 utilisateurs (9001 à 9005, dont un compte inactif), 2 dictionnaires (français et anglais), 6 parties et 11 participations.

| Partie | Statut | Particularité |
|---|---|---|
| 9001 | `terminee` | Grille 4 x 4 avec une case `QU`, 9 propositions, les quatre motifs de rejet (dont un doublon) |
| 9002 | `terminee` | Deux joueurs à égalité (même rang) |
| 9003 | `en_cours` | Pas de résultat ; le joueur 9001 y a déjà marqué 1 point |
| 9004 | `en_attente` | Un seul joueur, aucune proposition |
| 9005 | `annulee` | Un des joueurs est un compte inactif |
| 9006 | `terminee` | Grille 3 x 5, dictionnaire anglais, pas de `QU` |

Le jeu couvre les cas utiles : chaque statut, deux formats de grille, deux langues, des chemins `null` (mot absent de la grille), des motifs de rejet variés, une égalité au classement.

Test associé : `sql/tests/03_tests_donnees_test.sql`. Il vérifie les comptages et la cohérence interne du jeu : les joueurs du JSON sont ceux de `participation` (dans les deux sens), le score de chaque joueur est égal à la somme des points de ses propositions valides, les propositions valides ont des points et pas de motif, les propositions rejetées ont 0 point et un motif, les classements sont corrects, une partie en attente n'a aucune proposition, une partie non terminée n'a pas de résultat. Chaque contrôle doit afficher 0 écart.

### 4.2 Le jeu de volume

Avec six parties, PostgreSQL parcourt toujours toute la table : un index ne change rien et on ne peut rien mesurer. Le jeu de volume fournit assez de lignes pour que les plans d'exécution aient un sens.

Principe : un script SQL génère les données avec `generate_series`, et utilise la fonction de hachage `hashtext` pour tirer les valeurs (statut, taille de grille, langue, lettres). Le résultat est donc **reproductible** : deux exécutions donnent exactement les mêmes données. Le nombre de parties se règle par `-v nb_parties=...` (10 000 par défaut).

Résultat avec la valeur par défaut :

| Élément | Valeur |
|---|---|
| Utilisateurs | 300 |
| Dictionnaires | 2 |
| Parties | 10 000 |
| Participations | 29 952 |
| Propositions de mots | 223 942, dont 70,19 % valides |
| Durées de partie | 60, 120, 180 et 300 s, à peu près un quart chacune |
| Formats de grille | 4 x 4 pour 75 %, 5 x 5 pour 15 %, 3 x 5 pour 10 % |
| Langue | 84,48 % français, 15,52 % anglais (la case `QU` n'existe qu'en français) |
| Taille de la table | 13 Mo, environ 1 250 octets par document |

Limite à connaître : les chemins des mots sont **synthétiques**. Les cases ne sont pas vérifiées par le moteur de jeu, donc un chemin n'est pas toujours une vraie suite de cases voisines. Ce jeu sert aux mesures de performance, pas à valider la logique du jeu. Le contrôle de cohérence des chemins (partie 7) le signale, et c'est attendu.

Test associé : `sql/tests/05_tests_donnees_volume.sql` : huit contrôles à 0 (participations et JSON concordants, scores égaux à la somme des points, propositions valides et rejetées correctes, classements corrects, aucune proposition dans une partie en attente, aucun résultat dans une partie non terminée) et les répartitions du tableau ci-dessus.

---

## 5. Interroger le JSON avec les opérateurs PostgreSQL

Fichier : `sql/04_requetes_json.sql`. Test associé : `sql/tests/04_tests_requetes_json.sql`. Pour chaque requête, il compare le résultat obtenu à un résultat attendu écrit à la main dans le script (deux `EXCEPT ALL`, un dans chaque sens, pour détecter une ligne en trop comme une ligne manquante). Il affiche 19 contrôles, tous à 0. Les requêtes s'exécutent sur le jeu de test (partie 4.1), où les résultats sont connus à l'avance ; le test doit être lancé sans le jeu de volume, car les requêtes portent sur toute la table.

### 5.1 Les opérateurs et fonctions utilisés

| Opérateur ou fonction | Rôle | Exemple d'usage |
|---|---|---|
| `->` | Accède à un élément et renvoie du JSONB | `donnees -> 'config'` |
| `->>` | Même chose mais renvoie du texte | `donnees -> 'config' ->> 'lignes'` |
| `#>` et `#>>` | Accès par chemin (JSONB, puis texte) | `donnees #>> '{config,duree_s}'` |
| `@>` | Contient (confinement) | `donnees -> 'joueurs' @> '[{"id_utilisateur":9001}]'` |
| `?` | Une clé ou un élément texte existe | `donnees -> 'grille' ? 'QU'` |
| `?\|` | Au moins un de ces éléments existe | `... ?\| ARRAY['QU','Z']` |
| `?&` | Tous ces éléments existent | `... ?& ARRAY['QU','J']` |
| `@?` | Un chemin jsonpath renvoie au moins un résultat | `donnees @? '$.joueurs[*].propositions[*] ? (@.motif_rejet == "doublon")'` |
| `jsonb_array_elements`, `jsonb_array_elements_text` | Transforment un tableau JSON en lignes | Parcourir joueurs et propositions |
| `WITH ORDINALITY` | Ajoute le rang de chaque élément | Position d'une case dans la grille |
| `jsonb_typeof`, `jsonb_array_length` | Type d'une valeur, longueur d'un tableau | Distinguer un chemin absent d'un chemin vide |
| `jsonb_set`, `\|\|`, `-` | Modifier une valeur, fusionner, supprimer une clé | Mise à jour d'un document |

### 5.2 Les 14 requêtes

| N° | Question posée | Techniques | Résultat attendu sur le jeu de test |
|---|---|---|---|
| 1 | Configuration de chaque partie | `->`, `->>`, conversion en entier | 6 lignes, la partie 9006 est en 3 x 5 |
| 2 | Grille d'une partie, case par case | `jsonb_array_elements_text`, `WITH ORDINALITY` | 16 cases, `QU` en position 8 |
| 3 | Grilles contenant `QU` | `?` | parties 9001 à 9005 |
| 4a | Grilles contenant `QU` ou `Z` | `?\|` | parties 9001 à 9005 |
| 4b | Grilles contenant `QU` et `J` | `?&` | parties 9001 à 9005 |
| 5 | Parties d'un joueur, lues dans le JSON | `@>` | 9001 et 9003 |
| 6 | Parties du même joueur, par la table `participation` | jointure | les mêmes que la requête 5 |
| 7 | Scores d'un joueur, avec son pseudo | `jsonb_array_elements`, jointure sur `php_utilisateurs` | 3 points en 9001, 1 point en 9003 |
| 8 | Mots valides d'un joueur dans une partie | double dépliage (joueurs, puis propositions) | OUI, VIRE, RIVE |
| 9 | Nombre de rejets par motif | dépliage, `GROUP BY` | 4, 2, 1 et 1 selon le motif |
| 10a | Propositions qui ont un chemin, avec sa longueur | `#>`, `#>>`, `jsonb_typeof`, `jsonb_array_length` | 21 propositions |
| 10b | Propositions sans chemin | `jsonb_typeof(...) = 'null'` | 4 propositions |
| 11 | Classement des parties terminées 9001 et 9002 | `#>`, dépliage | 4 joueurs, dont 2 à égalité |
| 12 | Modifier un document puis annuler | `jsonb_set`, `\|\|`, `-` dans une transaction, `ROLLBACK` | durée portée à 240, clé ajoutée, `solutions` retirée, puis état initial retrouvé |
| 13 | Mots valides les plus trouvés | dépliage, `GROUP BY`, tri | OUI en tête avec 5 |
| 14 | Parties contenant un doublon | `@?` (jsonpath) | partie 9001 |

### 5.3 Points qui demandent de l'attention

- **`->` renvoie du JSON, `->>` renvoie du texte.** Pour comparer ou calculer, on convertit : `(donnees -> 'config' ->> 'lignes')::integer`.
- **Un `null` JSON n'est pas un `NULL` SQL.** Le chemin d'un mot absent de la grille vaut `null` en JSON. L'opérateur `->` renvoie alors une valeur JSONB qui existe (de type `null`) et non un `NULL` SQL. Le test `IS NULL` ne le voit pas. Il faut utiliser `jsonb_typeof(...) = 'null'`. Avant d'appeler `jsonb_array_length` sur un chemin, on vérifie aussi que c'est bien un tableau.
- **L'opérateur `?` et PHP.** Avec PDO, le point d'interrogation est lu comme un paramètre positionnel. Pour éviter la confusion, utiliser la fonction équivalente `jsonb_exists(...)`, des paramètres nommés, ou écrire `??`. Les fonctions équivalentes sont `jsonb_exists`, `jsonb_exists_any`, `jsonb_exists_all`.
- **`@>` ou jsonpath.** `@>` compare une structure complète : pour chercher un joueur, on écrit le document partiel à retrouver. Le jsonpath (`@?`) filtre directement une propriété imbriquée, par exemple un motif de rejet, avec une condition. Les deux répondent à des besoins différents.
- **`jsonb_set` ne modifie rien seul.** Elle renvoie un nouveau document : il faut l'utiliser dans un `UPDATE`. La requête 12 le fait dans une transaction annulée, pour ne pas toucher aux données de test.
- **Trois façons de trouver les parties d'un joueur** (requêtes 5, 6 et le jsonpath de la partie 6) donnent le même résultat. Un test le vérifie. Leurs performances sont comparées à la partie 6.

---

## 6. Les index

Fichiers : `sql/05_index.sql` (création des cinq index retenus), `sql/05_suppression_index.sql`, `sql/05_mesures_index.sql` (protocole de mesure), `sql/tests/05_tests_index.sql`. Les sorties complètes des mesures sont produites par `sql/05_mesures_index.sql`.

### 6.1 Ce qu'on cherche à démontrer

La consigne demande des index adaptés aux données JSON. « Adapté » se démontre : on mesure la même requête avant et après l'index, avec `EXPLAIN (ANALYZE, BUFFERS)`, sur un jeu assez grand (10 000 parties, partie 4.2), et on ne garde que les index qui rapportent plus qu'ils ne coûtent.

Règle de conservation fixée avant les mesures : un index est retenu s'il accélère au moins 3 fois une requête qui renvoie au plus 10 % des lignes, et si sa taille reste inférieure à celle de la table. Chaque index a un coût : de la place sur le disque et du travail à chaque écriture.

### 6.2 Notions utiles

- **Index GIN.** C'est un index inversé : à chaque élément indexé (une clé, une valeur, un mot), il associe la liste des lignes qui le contiennent. Il convient aux colonnes qui contiennent plusieurs éléments, comme un tableau ou un document JSONB.
- **Deux classes d'opérateurs pour JSONB.** `jsonb_ops` (par défaut) indexe séparément les clés et les valeurs et prend en charge `?`, `?|`, `?&`, `@>`. `jsonb_path_ops` indexe une valeur avec son chemin, ce qui donne en général un index plus précis pour `@>` et les chemins jsonpath, mais il ne prend pas en charge `?`, `?|` ni `?&`.
- **Index d'expression.** Il stocke le résultat d'un calcul, par exemple `donnees -> 'grille'`. PostgreSQL ne l'utilise que si la requête écrit **la même expression**. Deux écritures qui donnent le même résultat ne sont pas interchangeables pour le planificateur.
- **Sélectivité.** Une requête est sélective quand elle renvoie peu de lignes. Si elle en renvoie beaucoup, lire l'index puis aller chercher chaque ligne dans la table coûte plus cher qu'un parcours complet.
- **Lire un plan.** On part du nœud du haut et on descend. `Seq Scan` parcourt toute la table. `Bitmap Index Scan` repère dans l'index les lignes candidates. `Bitmap Heap Scan` lit les pages de la table correspondantes et revérifie le filtre. On compare les lignes estimées aux lignes réelles, puis `Execution Time`. Les coûts affichés sont des estimations, pas des millisecondes. Dans les tampons, `hit` désigne une page déjà en mémoire cache, `read` une page chargée.

### 6.3 Les huit requêtes mesurées

Les mesures utilisent le joueur 100001, qui figure dans 85 parties.

| Requête | Recherche | Lignes | Part de la table |
|---|---|---:|---:|
| M1 | Grilles contenant la lettre `Z` (`?` sur `donnees -> 'grille'`) | 492 | 4,92 % |
| M2 | Grilles contenant `QU` (même forme) | 2 947 | 29,47 % |
| M3 | Parties du joueur, dans le JSON (`@>` sur `donnees -> 'joueurs'`) | 85 | 0,85 % |
| M4 | Parties du joueur, par jointure avec `participation` | 85 | 0,85 % |
| M5 | Parties du joueur, par jsonpath (`@?`) | 85 | 0,85 % |
| M6 | Parties en 5 lignes avec une durée de 300 s (`@>` sur `config`) | 365 | 3,65 % |
| M7 | Parties dont le meilleur score est d'au moins 23 | 307 | 3,07 % |
| M8 | Parties terminées dans une semaine donnée | 532 | 5,32 % |

M3, M4 et M5 renvoient exactement les mêmes 85 parties : les trois façons de répondre à la même question sont comparables.

### 6.4 Résultats

Chaque temps est la médiane de trois exécutions successives, en millisecondes. Le gain est le temps sans index divisé par le temps avec l'index.

| Requête | Sans index | Avec l'index retenu | Gain | Index utilisé |
|---|---:|---:|---:|---|
| M1 | 33,628 | 1,873 | 17,95 fois | `ix_partie_grille_gin` |
| M2 | 32,784 | 32,604 | aucun | parcours complet conservé par PostgreSQL |
| M3 | 35,185 | 0,392 | 89,76 fois | `ix_partie_joueurs_gin_path` |
| M4 | 0,127 | 0,127 | aucun besoin | `ix_participation_utilisateur` (déjà présent) |
| M5 | 35,813 | 0,385 | 93,02 fois | `ix_partie_donnees_gin_path` |
| M6 | 33,385 | 1,535 | 21,75 fois | `ix_partie_donnees_gin_path` |
| M7 | 31,893 | 0,179 | 178,17 fois | `ix_partie_meilleur_score` |
| M8 | 1,012 | 0,121 | 8,36 fois | `ix_partie_statut_date_fin` |

### 6.5 Les cinq index retenus

| Index | Définition | Sert à | Taille | Part de la table |
|---|---|---|---:|---:|
| `ix_partie_donnees_gin_path` | GIN `jsonb_path_ops` sur `donnees` | M5, M6 : confinement sur `config`, jsonpath | 2 560 ko | 19,06 % |
| `ix_partie_joueurs_gin_path` | GIN `jsonb_path_ops` sur `donnees -> 'joueurs'` | M3 : parties d'un joueur dans le JSON | 1 816 ko | 13,52 % |
| `ix_partie_grille_gin` | GIN sur `donnees -> 'grille'` | M1 : lettres rares dans la grille | 312 ko | 2,32 % |
| `ix_partie_meilleur_score` | B-tree sur le score du premier du classement, converti en entier | M7 : seuil de score | 88 ko | 0,66 % |
| `ix_partie_statut_date_fin` | B-tree sur (`statut`, `date_fin`) | M8 : parties terminées sur une période | 360 ko | 2,68 % |

La table fait 13 Mo, les cinq index ensemble environ 5 Mo.

Pourquoi ces choix :

- **Deux GIN sur `donnees`, ce n'est pas un doublon.** Le GIN global sert les requêtes qui portent sur le document entier ou sur `config`. La requête M3 filtre sur `donnees -> 'joueurs'` : seul l'index posé sur cette expression exacte peut la servir. Les deux GIN globaux ont été essayés sur M3, aucun n'est utilisé.
- **`jsonb_path_ops` pour le GIN global.** Pour M6, avec `jsonb_ops` PostgreSQL retient 2 295 lignes candidates et en écarte 1 930 à la revérification (gain de 3,95 fois seulement). Avec `jsonb_path_ops`, le bitmap contient 365 candidats pour 365 résultats (gain de 21,75 fois).
- **GIN sur la grille sans classe particulière.** Les opérateurs `?`, `?|` et `?&` ne sont pris en charge que par `jsonb_ops`.
- **L'index B-tree de M7 est un index d'expression** (`(donnees #>> '{resultat,classement,0,score}')::integer`). La requête doit reprendre exactement cette expression. Un témoin (M7bis) écrit la même condition avec `->` puis `->>` : il renvoie les mêmes 307 parties mais n'utilise pas l'index (31,7 ms), faute de correspondance d'expression.
- **M4 n'a pas besoin d'un nouvel index.** La jointure par `participation` utilise `ix_participation_utilisateur`, déjà posé au schéma, et répond en 0,127 ms : environ trois fois plus vite que M3 avec son GIN. Pour « les parties d'un joueur », la table `participation` reste donc la voie la plus rapide, ce qui confirme le choix de la partie 2.3.

### 6.6 Index essayés et écartés

| Index | Raison |
|---|---|
| GIN `jsonb_ops` sur `donnees` | Gains inférieurs à `jsonb_path_ops` sur M5 (77 fois contre 93 fois) et surtout M6 (3,95 fois contre 21,75 fois), et écriture plus coûteuse |
| B-tree sur `id_dictionnaire` | Aucune des huit requêtes ne filtre sur le dictionnaire, aucun gain démontré |

### 6.7 Cas où l'index ne sert pas : M2

M2 renvoie 29,47 % des lignes. PostgreSQL choisit le parcours complet de la table (32,6 ms), même avec l'index sur la grille. Avec l'index forcé (désactivation temporaire du parcours complet dans une transaction annulée), la requête a pourtant duré 14,8 ms sur ce jeu, cache chaud. Le planificateur travaille sur des estimations de coût, et ses réglages par défaut supposent un disque dur lent pour les accès dispersés. L'enseignement : un index n'est pas toujours utilisé, et le plan choisi n'est pas toujours le plus rapide mesuré. On ne le force pas en production, on explique le choix.

### 6.8 Coût en écriture

La mise à jour de 1 000 parties (exécutée puis annulée) a été mesurée une fois pour chaque variante :

| Variante | Temps | Rapport |
|---|---:|---:|
| Sans index candidat | 71,030 ms | 1,00 |
| GIN `jsonb_ops` global | 125,724 ms | 1,77 |
| GIN `jsonb_path_ops` global | 95,898 ms | 1,35 |
| GIN `jsonb_path_ops` sur joueurs | 89,334 ms | 1,26 |
| GIN grille | 66,109 ms | 0,93 |
| Les sept candidats ensemble | 212,642 ms | 2,99 |

Les index GIN ralentissent les écritures sur `donnees`. Une seule mesure par variante ne permet pas de conclure plus finement : l'écart du GIN grille avec la référence est dans le bruit. Le chiffre de 2,99 fois concerne les **sept** candidats, dont deux n'ont pas été retenus ; le coût des cinq index retenus seuls n'a pas été mesuré. Pour Boggle, une partie est écrite une fois et lue souvent, ce coût est acceptable.

### 6.9 Vérifications

`sql/tests/05_tests_index.sql` vérifie que les cinq index existent, qu'ils sont valides et de la bonne méthode, puis que chacune des huit requêtes renvoie **le même nombre de lignes et la même empreinte** avec et sans parcours d'index. Un index ne doit jamais changer un résultat, seulement le temps de calcul. Une comparaison directe de M3, M4 et M5 s'ajoute. Tous les contrôles affichent 0.

Après la mesure, le contenu des parties est identique (même empreinte avant et après).

### 6.10 Limites des mesures

Une machine, PostgreSQL 18.6 local, un jeu synthétique de 10 000 parties, cache chaud, aucune charge simultanée. Les durées donnent des ordres de grandeur et pas des valeurs garanties sur la base hébergée. Une vérification indépendante sur PostgreSQL 16 a donné les mêmes plans d'exécution et les mêmes tailles d'index.

---

## 7. Fonctions stockées

La consigne demande une routine stockée qui affiche une partie avec un simple `SELECT`. Le module en fournit cinq, regroupées dans `sql/06_fonctions.sql` et toutes placées dans le schéma `boggle`. Leur contrat d'appel (noms, paramètres, colonnes de sortie) est fixé dans `CONTRAT_INTERFACE_L2.md` : c'est ce que les modules PHP et Java appellent.

| Fonction | Rôle | Retour | Volatilité |
|---|---|---|---|
| `afficher_partie(p_id_partie)` | Affiche grille, joueurs, propositions et classement d'une partie | Table de 16 colonnes | STABLE |
| `classement_partie(p_id_partie)` | Classe les joueurs d'une partie, ex aequo compris | Table de 4 colonnes | STABLE |
| `parties_du_joueur(p_id_utilisateur)` | Historique d'un joueur pour le tableau de bord PHP | Table de 8 colonnes | STABLE |
| `controler_partie(p_id_partie)` | Vérifie onze invariants de cohérence | Table de 2 colonnes | STABLE |
| `enregistrer_partie(...)` | Insère une partie et ses participations | Identifiant de la partie | VOLATILE |

### 7.1 Pourquoi des fonctions en SQL pur

Trois choix structurent l'ensemble.

- **Fonction plutôt que procédure.** Une fonction qui renvoie une table (`RETURNS TABLE`) s'utilise dans un `FROM`, donc avec un simple `SELECT * FROM boggle.afficher_partie(9001);`. Une procédure ne s'appelle que par `CALL` et ne peut pas alimenter un `SELECT`. L'exigence de la consigne impose donc la fonction.
- **`LANGUAGE sql` plutôt que PL/pgSQL.** PL/pgSQL n'a pas été vu en cours. Une fonction SQL est une requête nommée : elle reste lisible, PostgreSQL peut l'inclure dans le plan de la requête appelante, et elle suffit ici, car aucune boucle ni aucun test procédural n'est nécessaire.
- **Volatilité déclarée.** `STABLE` indique que la fonction ne modifie rien et donne le même résultat dans une même requête, ce qui convient aux lectures. `enregistrer_partie` écrit : elle est `VOLATILE`, valeur par défaut, et ne doit jamais être déclarée `STABLE`.

Autres points communs :

- les lectures sont `RETURNS NULL ON NULL INPUT` : appelées avec `NULL`, elles renvoient zéro ligne au lieu de chercher une partie inexistante ;
- chaque table est écrite avec son schéma (`boggle.partie`, `public.php_utilisateurs`) pour ne pas dépendre de `search_path` ;
- le corps est entouré de `$fonction$` pour pouvoir écrire des apostrophes sans les doubler ;
- le script est dans une transaction (`BEGIN` ... `COMMIT`) : soit les cinq fonctions existent, soit aucune ;
- `CREATE OR REPLACE` permet de relancer le script ; chaque fonction porte un `COMMENT ON FUNCTION`.

### 7.2 `afficher_partie` : l'exigence de la consigne

`SELECT * FROM boggle.afficher_partie(9001);` renvoie une ligne par proposition, avec les informations de la partie répétées sur chaque ligne : identifiant, statut, dates, dictionnaire (langue et version), grille mise en forme (`G A I R | R U V E | QU E O T | A S M J`), joueur, rang, score, mot, chemin (`10 > 5 > 2`), temps, validité, points, motif de rejet et, en dernière colonne, `abandon_t_ms`.

Comment le JSON est « déplié » :

- `jsonb_array_elements` transforme un tableau JSON en lignes. Il sert pour les joueurs puis, pour chaque joueur, pour ses propositions ;
- `jsonb_array_elements_text ... WITH ORDINALITY` ajoute le numéro d'ordre de chaque élément. C'est ce numéro qui permet de reconstituer les lignes de la grille (division entière de la position par le nombre de colonnes) et de numéroter les cases d'un chemin dans l'ordre ;
- `LATERAL` autorise une jointure à utiliser les colonnes de ce qui précède dans le `FROM` : sans lui, le tableau des propositions d'un joueur ne pourrait pas dépendre de ce joueur ;
- les jointures sont des `LEFT JOIN LATERAL ... ON true` pour garder la partie même quand un tableau est vide : une partie en attente ou un joueur sans proposition produit une ligne avec des colonnes `NULL`, au lieu de disparaître ;
- le rang provient du classement enregistré dans le JSON (`resultat.classement`). Une partie non terminée n'en a pas : la colonne vaut alors `NULL`, ce qui est normal ;
- le `CASE WHEN jsonb_typeof(...) = 'array'` devant chaque dépliage évite une erreur si une clé contient autre chose qu'un tableau (même raison que dans les contraintes de la partie 3.4) ;
- le tri est `rang`, puis pseudo, puis temps de la proposition, pour un affichage reproductible.

### 7.3 `classement_partie` : rangs et égalités

La fonction lit les scores enregistrés dans le JSON et calcule le rang avec la fonction de fenêtre `rank() OVER (ORDER BY score DESC)`. `rank()` donne le même rang aux ex aequo et saute les rangs suivants : deux joueurs à 2 points sont tous deux premiers, le suivant est troisième. C'est la règle d'un classement sportif. Un tri sur le pseudo départage seulement l'affichage et ne change pas le rang.

La fonction fonctionne aussi pour une partie en cours : le classement est alors provisoire, calculé à la volée. Pour une partie terminée, il est cohérent avec `resultat.classement`, ce que vérifie `controler_partie`.

### 7.4 `parties_du_joueur` : l'historique pour PHP

Le tableau de bord du serveur PHP affiche les parties d'un joueur. La fonction part de la table `participation` (clé primaire sur le couple partie et joueur, index `ix_participation_utilisateur` pour la recherche inverse) : c'est précisément la raison d'être de cette table (partie 2.3), qui évite de parcourir le JSON de toutes les parties. Pour chaque participation, elle va lire le score et le rang dans le JSON de la partie et renvoie le nombre de joueurs. Le rang n'est lu que pour une partie terminée. Les parties sont triées de la plus récente à la plus ancienne, les parties sans date de début en dernier.

Depuis le 23/11/2026, elle renvoie aussi `adversaires` (pseudos des autres participants, triés et séparés par une virgule, `NULL` si le joueur était seul) et `mots_trouves` (nombre de propositions valides du joueur : un doublon refusé n'est pas compté). Les adversaires viennent de `participation`, jointe à `php_utilisateurs` pour les pseudos ; les mots viennent du JSON du joueur. Comme le type de retour change, `CREATE OR REPLACE` ne suffit pas : le script supprime l'ancienne fonction (`DROP FUNCTION IF EXISTS`) puis la recrée dans la même transaction.

### 7.5 `controler_partie` : la cohérence entre JSON et tables

Le modèle hybride (partie 2.3) accepte une redondance : joueurs dans le JSON et dans `participation`, scores et points, classement et scores. Cette fonction détecte les incohérences. Elle renvoie toujours onze lignes (`controle`, `ecarts`) : un contrôle à 0 est réussi, une valeur positive donne le nombre d'écarts trouvés.

| N° | Contrôle | Ce qu'il détecte |
|---|---|---|
| 1 | `partie_existe` | L'identifiant n'existe pas (1) ou existe (0) |
| 2 | `joueurs_sans_participation` | Un joueur du JSON n'a pas de ligne dans `participation` |
| 3 | `participations_hors_json` | Une participation n'a pas de joueur dans le JSON |
| 4 | `score_somme_points` | Le score d'un joueur diffère de la somme des points de ses propositions valides |
| 5 | `proposition_incoherente` | Une proposition valide sans points ou avec motif, ou une rejetée avec points ou sans motif connu |
| 6 | `doublon_non_signale` | Un mot validé plusieurs fois par le même joueur |
| 7 | `classement_incoherent` | Classement absent ou différent du classement recalculé (partie terminée) ; résultat présent sur une partie non terminée |
| 8 | `cases_invalides` | Une case de la grille qui n'est pas une ou deux lettres majuscules |
| 9 | `chemins_incoherents` | Un chemin dont les cases se répètent, sortent de la grille, ne sont pas adjacentes ou ne reconstituent pas le mot |
| 10 | `chemin_absent_incoherent` | Une proposition rejetée pour `absent_grille` qui possède pourtant un chemin |
| 11 | `abandon_incoherent` | Un `abandon_t_ms` négatif, non entier, supérieur à la durée de la partie, ou antérieur à une proposition du joueur |

Points techniques à connaître :

- **Une seule requête, plusieurs étapes nommées.** Chaque étape est un `WITH` (CTE) : la partie lue, les joueurs, les propositions, les sommes, etc. La requête finale assemble les onze résultats avec `VALUES`, ce qui garantit leur ordre fixe.
- **Typage défensif.** Toute valeur du JSON passe par `jsonb_typeof` avant d'être convertie : un score écrit `"abc"` ou un chemin qui n'est pas un tableau produit un écart, et non une erreur d'exécution. Un contrôle qui plante sur une donnée corrompue serait inutile.
- **Classement : `EXCEPT ALL` dans les deux sens.** Le classement attendu (recalculé par `rank()`) est comparé au classement enregistré. `A EXCEPT ALL B` donne ce qui est dans A et pas dans B en tenant compte des doublons ; on le fait dans les deux sens et on réunit avec `UNION ALL`. Zéro ligne signifie que les deux ensembles sont identiques.
- **Adjacence des chemins : `lag()`.** Pour chaque case d'un chemin, `lag` donne la ligne et la colonne de la case précédente. Deux cases sont adjacentes si l'écart en ligne et en colonne vaut au plus 1. Le numéro de case est converti en coordonnées par la division entière et le reste par le nombre de colonnes. Un chemin est valide si ses cases sont toutes distinctes, toutes présentes dans la grille, adjacentes, et si les lettres reconstituées redonnent le mot.
- **Ce que la fonction ne fait pas.** Elle ne recalcule pas le score selon la politique du jeu et ne vérifie pas qu'un mot appartient au dictionnaire : ces règles relèvent du moteur C et du module Java. Elle contrôle la cohérence interne de ce qui est stocké.

### 7.6 `enregistrer_partie` : une écriture atomique

Signature : `enregistrer_partie(p_id_dictionnaire, p_statut, p_date_debut, p_date_fin, p_donnees)` ; elle renvoie l'identifiant de la partie créée.

Une partie et ses participations doivent exister ensemble ou pas du tout. La fonction le garantit en une seule instruction `WITH` qui enchaîne deux `INSERT` :

1. le premier insère la partie et renvoie son identifiant grâce à `RETURNING` ;
2. le second insère une participation par joueur du JSON, en utilisant cet identifiant.

Une instruction SQL est atomique : si le second `INSERT` échoue (utilisateur inconnu, par exemple), le premier est annulé aussi. L'appelant n'a pas besoin de gérer une transaction pour ce cas.

Règles appliquées :

- **le score n'est jamais recalculé** : il vient du jeu et est enregistré tel quel ;
- **le rang est calculé ici** pour une partie `terminee` : le champ `resultat.classement` est reconstruit à partir des scores (`rank()`, ex aequo, trié par rang puis identifiant) et remplace celui que l'appelant aurait fourni. L'appelant n'a donc pas à le fabriquer ;
- **les autres statuts** conservent le JSON fourni tel quel : une partie annulée ou abandonnée est enregistrée avec ses données partielles, comme décidé dans le contrat ;
- **la date de création** vaut `LEAST(now(), p_date_debut)` : une partie enregistrée après coup garde une chronologie valide, car les contraintes imposent `date_debut >= date_creation` ;
- toutes les contraintes du schéma (clés étrangères, `CHECK` sur le statut, les dates et la structure du JSON) restent actives : une donnée invalide est refusée par la base.

### 7.7 Appeler les fonctions

```sql
SELECT * FROM boggle.afficher_partie(9001);
SELECT * FROM boggle.classement_partie(9001);
SELECT * FROM boggle.parties_du_joueur(9001);
SELECT * FROM boggle.controler_partie(9001);
SELECT boggle.enregistrer_partie(9001, 'terminee', now() - interval '3 minutes', now(), :'donnees'::jsonb);
```

Depuis PHP avec PDO, on utilise des paramètres nommés (`SELECT * FROM boggle.afficher_partie(:id)`). Le JSON passe en texte avec un transtypage `::jsonb`. L'opérateur `?` de JSONB apparaît dans le corps de `controler_partie`, mais ce corps s'exécute côté serveur : PDO ne le lit pas et il n'y a aucun conflit. Le piège décrit en partie 5.3 ne concerne que les requêtes écrites dans le code PHP.

### 7.8 Tests : `sql/tests/06_tests_fonctions.sql`

Le script s'appuie sur le jeu de test (`03_donnees_test.sql`) et compare chaque résultat à des valeurs écrites à la main, avec `EXCEPT ALL` dans les deux sens : le nombre d'écarts attendu est 0.

- **CT-FN-01 et 02** : affichage de la partie 9001 (neuf lignes, ordre exact, grille exacte), puis cas limites : partie en attente (une ligne sans proposition), partie en cours (pas de rang), grille 3 x 5 avec dictionnaire anglais, identifiant inexistant (zéro ligne), partie sans joueur (une ligne avec joueur `NULL`), joueur ayant abandonné.
- **CT-FN-03** : classements, dont l'ex aequo de la partie 9002 et le classement provisoire de la partie 9003.
- **CT-FN-04** : historique des cinq joueurs sur les huit colonnes (ordre, rangs, adversaires, mots trouvés), puis joueur inexistant et `NULL` (zéro ligne).
- **CT-FN-05** : six parties, onze contrôles, soit 66 résultats à 0, et le cas de la partie inexistante.
- **CT-FN-07** : enregistrement d'une partie terminée (classement reconstruit, participations créées, date de création ramenée dans le passé), d'une partie en attente (JSON conservé) et trois refus attendus (utilisateur inconnu, dictionnaire inconnu, JSON sans clés obligatoires).
- **CT-FN-06 a à j** : dix corruptions volontaires. Dans une transaction annulée à la fin, on abîme une donnée (score modifié, participation supprimée, joueur sans participation, zéro point pour un mot valide, chemin non adjacent, case en minuscule, rang falsifié, chemin ajouté à un mot rejeté, case répétée, abandon avant la dernière proposition) puis on vérifie que le contrôle signale exactement les écarts attendus et aucun autre.

Les corruptions sont la preuve que `controler_partie` détecte vraiment les erreurs : un contrôle qui renvoie toujours 0 passerait les tests de cohérence sans rien valider. Toutes les écritures des tests sont annulées (`ROLLBACK`) : la base retrouve son état initial.

Ce script a aussi été rejoué le 12/11/2026 sur la branche de développement de la base hébergée (Neon, PostgreSQL 18.6) : tous les contrôles sont à 0, les dix corruptions donnent l'écart attendu et les trois refus de contraintes sont obtenus. Les fonctions donnent donc les mêmes résultats en local et sur l'hébergeur.

Le script modifié le 23/11/2026 (ajout des adversaires et des mots trouvés) a été rejoué en local, puis sur la branche de développement de Neon (tous les contrôles à 0, trois refus de contraintes attendus), puis déployé sur la branche de production par l'étudiant. Sur la production, seule la signature de `parties_du_joueur` est vérifiée : les tests attendent le jeu de test, qui n'y est pas.

### 7.9 Retrait

`sql/06_suppression_fonctions.sql` supprime les cinq fonctions. Le script de création du schéma (`02_schema_boggle.sql`) supprime aussi le schéma `boggle` et donc ses fonctions.

---

## 8. Rejouer l'ensemble

Toutes les commandes se lancent depuis la racine du dépôt (dossier `code`), sur une base locale ou une branche de développement. L'option `-X` ignore les fichiers de configuration personnels de `psql`.

| Étape | Commande | Résultat attendu |
|---|---|---|
| 1 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/01_schema.sql` | Aucune erreur |
| 2 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/02_schema_boggle.sql` | Aucune erreur |
| 3 | `psql -X -d <base> -f sql/tests/02_tests_schema_boggle.sql` | 15 erreurs attendues, test 16 à 0 (sans `ON_ERROR_STOP` : les erreurs sont voulues) |
| 4 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/03_donnees_test.sql` | Aucune erreur |
| 5 | `psql -X -d <base> -f sql/tests/03_tests_donnees_test.sql` | Tous les écarts à 0 |
| 6 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/04_requetes_json.sql` | Résultats de la partie 5.2 |
| 7 | `psql -X -d <base> -f sql/tests/04_tests_requetes_json.sql` | 19 contrôles à 0 |
| 8 | `psql -X -d <base> -f sql/03_nettoyage_donnees_test.sql` | Retire le jeu de test avant de charger le volume |
| 9 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/05_donnees_volume.sql` | 10 000 parties |
| 10 | `psql -X -d <base> -f sql/tests/05_tests_donnees_volume.sql` | 8 contrôles à 0 |
| 11 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/05_index.sql` | Cinq index créés |
| 12 | `psql -X -d <base> -f sql/tests/05_tests_index.sql` | Tous les écarts à 0 |
| 13 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/05_mesures_index.sql` | Protocole de mesure complet ; à la fin, la base est sans index candidat : relancer `05_index.sql` |
| 14 | `psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/06_fonctions.sql` | Cinq fonctions créées |
| 15 | `psql -X -d <base> -f sql/05_nettoyage_volume.sql` puis `sql/03_donnees_test.sql` | Retire le jeu de volume et recharge le jeu de test (ignorer le nettoyage si le volume n'est plus chargé) |
| 16 | `psql -X -d <base> -f sql/tests/06_tests_fonctions.sql` | Tous les écarts à 0 ; trois erreurs de contraintes attendues dans CT-FN-07 ; écritures annulées |

Rejouabilité : les scripts de données et d'index peuvent être relancés. Le script de création du schéma supprime et recrée le schéma `boggle`. Il ne doit jamais être lancé sur une base qui contient des données réelles.

Le test 04 doit être lancé sans le jeu de volume, et la mesure des index sans le jeu de test : les deux portent sur toute la table.

---

## 9. Limites et suites

- Les mesures d'index ont été faites sur un jeu synthétique, sur une machine, avec le cache chaud. Elles n'ont pas été refaites sur la base hébergée.
- Le calcul du score n'est pas dans la base. Le barème est appliqué par l'exécutable `score` du moteur C (3 ou 4 lettres 1 point, 5 lettres 2, 6 lettres 3, 7 lettres 5, 8 et plus 11, moins de 3 lettres 0). Les points du jeu de test sont illustratifs.
- Les scripts d'index et de fonctions ont été exécutés sur la base hébergée (Neon) par l'étudiant : d'abord sur une branche de développement avec le jeu de test, puis sur la branche de production, sans aucun jeu de test ni de volume. La production contient le schéma, les 5 index, les 5 fonctions, le dictionnaire français (1 551 367 mots, fourni par le module Java) et les parties enregistrées par le serveur PHP.
- L'intégration suit le contrat d'interface (`CONTRAT_INTERFACE_L2.md`). Le serveur PHP enregistre ses parties par `enregistrer_partie`. Test du 16/12/2026 en production : partie jouée sur le site avec quatre mots acceptés (score 4), des mots refusés (absents de la grille, trop court) ; la base renvoie le même score et le même nombre de mots que la page de résultat, et les 11 contrôles de `controler_partie` sont à 0. L'historique de chaque compte est disponible par `parties_du_joueur`. Depuis le 22/12/2026, la page « Mes parties » du site appelle cette fonction avec l'identifiant pris dans la session, et non dans l'adresse ; testé en production sur deux comptes (quatre parties pour `karl-test`, aucune pour l'autre compte, paramètre d'adresse ignoré).
- Les salons d'attente et la discussion entre joueurs relèvent du module Dev Web : leurs tables (`php_salons`, `php_salon_membres`, `php_salon_messages`) sont créées par `sql/01_schema.sql` et ne font pas partie du modèle de ce module. Le serveur interroge la base toutes les 2 secondes ; la base renvoie seulement les messages postérieurs à un identifiant donné et l'état d'un salon en une requête légère.
- Le coût en écriture des index retenus seuls n'a pas été mesuré séparément (partie 6.8).

---

## 10. Questions probables du jury

**Pourquoi JSONB et pas JSON ?** JSONB est stocké sous forme binaire : il peut être indexé avec un GIN et il est plus rapide à interroger. JSON conserve le texte tel quel et doit être relu à chaque requête.

**Pourquoi garder une table `participation` si les joueurs sont dans le JSON ?** Pour l'intégrité : clé étrangère vers l'utilisateur, interdiction de supprimer un joueur qui a joué, unicité du couple (partie, joueur), jointure rapide pour « les parties d'un joueur ». Le risque d'incohérence est contrôlé par une fonction (partie 2.3).

**Pourquoi des contraintes `CHECK` sur le JSON ?** Pour qu'aucun document mal formé n'entre dans la base : clés obligatoires, `joueurs` en tableau, grille de la bonne taille. Les règles plus fines sont vérifiées par une fonction de contrôle.

**Pourquoi un `CASE` dans la contrainte de la grille ?** PostgreSQL ne garantit pas l'ordre d'évaluation d'un `AND`. Sans `CASE`, `jsonb_array_length` pourrait s'exécuter sur une valeur qui n'est pas un tableau et provoquer une erreur.

**Quelle différence entre `->` et `->>` ?** `->` renvoie du JSONB, `->>` du texte. Pour comparer ou calculer, on convertit le texte (`::integer`).

**Pourquoi `jsonb_typeof` pour un chemin absent ?** Un `null` JSON est une valeur qui existe, différente du `NULL` SQL. `IS NULL` ne le détecte pas.

**Quand un index GIN est-il utile ?** Quand la requête cherche un élément dans un document ou un tableau et renvoie peu de lignes. Avec 29 % des lignes (M2), PostgreSQL préfère parcourir toute la table.

**`jsonb_ops` ou `jsonb_path_ops` ?** `jsonb_path_ops` donne un index plus précis pour `@>` et jsonpath (M6 : 21,75 fois plus rapide contre 3,95 fois), mais il ne prend pas en charge `?`, `?|`, `?&`.

**Pourquoi un index sur une expression, et pourquoi la requête doit-elle la reprendre exactement ?** L'index stocke le résultat du calcul. Le planificateur ne le reconnaît que si la requête écrit la même expression. M7bis le montre : mêmes résultats, mais pas d'index utilisé.

**Quel est le coût d'un index ?** De la place (les cinq index font environ 5 Mo pour une table de 13 Mo) et du temps à chaque écriture (jusqu'à 3 fois plus pour l'ensemble des sept candidats sur la mise à jour de 1 000 parties). On ne garde que ceux qui rapportent.

**Comment avez-vous testé ?** Des tests rejouables avec résultat attendu écrit à l'avance : 15 erreurs de contraintes, 19 contrôles de requêtes, 8 contrôles de volume, et pour les index le même résultat avec et sans parcours d'index.

**Pourquoi le score n'est-il pas calculé en SQL ?** Le calcul des points est fourni par le moteur de jeu en C (exécutable `score`), avec la politique choisie. Dupliquer ce calcul en SQL créerait deux implémentations à maintenir et risquerait des écarts. La base vérifie que les scores stockés sont cohérents avec les points des propositions.

**Pourquoi une fonction et pas une procédure ?** La consigne demande d'afficher une partie avec un simple `SELECT`. Une fonction qui renvoie une table s'utilise dans un `FROM`, une procédure ne s'appelle que par `CALL`.

**Pourquoi du SQL pur et pas du PL/pgSQL ?** PL/pgSQL n'a pas été vu en cours et aucune boucle ni test procédural n'est nécessaire. Une fonction SQL reste une requête nommée, lisible et intégrable au plan de l'appelant.

**À quoi servent `STABLE` et `VOLATILE` ?** Ils informent le planificateur. `STABLE` : la fonction ne modifie rien et donne le même résultat dans une même requête. `VOLATILE` : elle peut modifier la base, ce qui est le cas de `enregistrer_partie`.

**Que fait `LATERAL` ?** Il autorise un élément du `FROM` à utiliser les colonnes des éléments précédents. Sans lui, on ne pourrait pas déplier le tableau des propositions de chaque joueur.

**Quelle est la différence entre `rank()` et `row_number()` ?** `rank()` donne le même rang aux ex aequo et saute les suivants (1, 1, 3). `row_number()` numérote sans égalité. Un classement de jeu utilise `rank()`.

**Pourquoi `enregistrer_partie` est-elle atomique ?** Elle enchaîne deux `INSERT` dans une même instruction `WITH`, et une instruction SQL réussit ou échoue en entier : on n'obtient jamais une partie sans ses participations.

**Comment prouvez-vous que le contrôle de cohérence fonctionne ?** Par des corruptions volontaires dans une transaction annulée : on abîme une donnée et on vérifie que le contrôle signale exactement l'écart attendu et aucun autre.

**Pourquoi le rang est-il calculé en SQL alors que le score ne l'est pas ?** Le score dépend de la politique du jeu, portée par le moteur C. Le rang se déduit des scores par une règle simple et universelle, qu'il vaut mieux appliquer à un seul endroit.
