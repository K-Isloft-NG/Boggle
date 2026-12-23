# Base de données de Boggle (PostgreSQL)

Ce dossier contient la base de données de la plateforme Boggle : le schéma `boggle`, les données de test, les requêtes sur le JSON, les index, les fonctions stockées et leurs tests. La documentation complète (conception, choix, mesures) est dans `doc/DOCUMENTATION_L2.md`, avec le modèle de données (`doc/MCD_MLD.md`, schémas MCD et MLD dessinés dans Looping, fichier source `doc/MCD_Boggle_L2.loo`) et le contrat d'interface avec les autres modules (`doc/CONTRAT_INTERFACE_L2.md`).

## Ce que contient la base

| Objet | Rôle |
|---|---|
| `public.php_utilisateurs` | Comptes des joueurs (table créée par le serveur PHP, `01_schema.sql`) |
| `boggle.dictionnaire` | Un dictionnaire par langue et par version |
| `boggle.partie` | Une partie, avec tout son déroulement dans la colonne JSONB `donnees` |
| `boggle.participation` | Lien entre une partie et ses joueurs (clés étrangères) |

`01_schema.sql` crée aussi les autres tables du serveur PHP (réinitialisation du mot de passe, tentatives de connexion, salons d'attente et discussion). Elles appartiennent au module Dev Web et ne sont pas décrites ici.

Fonctions mises à disposition du serveur PHP (il appelle `enregistrer_partie` et `parties_du_joueur`) :

| Fonction | Rôle |
|---|---|
| `boggle.enregistrer_partie(dictionnaire, statut, debut, fin, donnees)` | Enregistre une partie et ses participations, renvoie son identifiant |
| `boggle.afficher_partie(id_partie)` | Affiche une partie complète par un simple `SELECT` |
| `boggle.classement_partie(id_partie)` | Classement des joueurs d'une partie |
| `boggle.parties_du_joueur(id_utilisateur)` | Historique d'un joueur, avec ses adversaires et ses mots trouvés |
| `boggle.controler_partie(id_partie)` | Onze contrôles de cohérence d'une partie (0 partout attendu) |

## Prérequis

- PostgreSQL 16 ou plus récent, et le client `psql`.
- Toutes les commandes se lancent depuis la racine du dépôt.
- `<base>` désigne le nom d'une base locale ou une chaîne de connexion. Ne jamais écrire une chaîne de connexion dans un fichier du dépôt.

## Installer une base de production (sans données de test)

```sh
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/01_schema.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/02_schema_boggle.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/05_index.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/06_fonctions.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f dictionnaire_fr.sql
```

Le script `dictionnaire_fr.sql` est produit par le dictionnaire Java (outil `SqlScriptMaker`, voir `jdict/README.md`). Il peut être relancé sans créer de doublon.

Vérification :

```sh
psql -X -d <base> -c "select count(*) from boggle.dictionnaire;"
psql -X -d <base> -c "select pg_get_function_result('boggle.parties_du_joueur(integer)'::regprocedure);"
```

## Rejouer les tests (base locale ou base de développement uniquement)

```sh
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/01_schema.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/02_schema_boggle.sql
psql -X -d <base> -f sql/tests/02_tests_schema_boggle.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/03_donnees_test.sql
psql -X -d <base> -f sql/tests/03_tests_donnees_test.sql
psql -X -d <base> -f sql/tests/04_tests_requetes_json.sql
psql -X -v ON_ERROR_STOP=1 -d <base> -f sql/06_fonctions.sql
psql -X -d <base> -f sql/tests/06_tests_fonctions.sql
```

Résultats attendus :

- `02_tests_schema_boggle.sql` : 15 erreurs attendues, chacune nommant sa contrainte, puis un contrôle de suppression en cascade à 0. Ce test se lance sans `ON_ERROR_STOP`, car les erreurs sont voulues.
- Les autres tests : chaque ligne `ecarts` vaut 0.
- `06_tests_fonctions.sql` : trois erreurs de contraintes attendues dans CT-FN-07, et dix corruptions volontaires toutes détectées. Toutes les écritures du test sont annulées.

Les index se mesurent sur le jeu de volume (10 000 parties). L'ordre complet, avec le chargement et le nettoyage du volume, est dans la partie 8 de `doc/DOCUMENTATION_L2.md`.

## Afficher une partie

```sql
SELECT * FROM boggle.afficher_partie(9001);
```

La partie 9001 fait partie du jeu de test : une grille 4 x 4 avec une case `QU`, deux joueurs et neuf propositions.

## Restaurer la copie de la base

Le fichier `sql/dump/boggle_dev_2026-12-16.sql` est une copie de la base de développement, produite par `pg_dump` 18 : schémas `boggle` et `public`, cinq index, cinq fonctions, jeu de test (6 parties, 5 comptes de test sans vrai mot de passe) et description des dictionnaires. Il ne contient ni compte réel ni secret. Il demande PostgreSQL 17 ou plus récent, serveur et client `psql`. Pour le recharger dans une base vide :

```sh
createdb boggle_copie
psql -X -v ON_ERROR_STOP=1 -d boggle_copie -f sql/dump/boggle_dev_2026-12-16.sql
psql -X -d boggle_copie -f sql/tests/06_tests_fonctions.sql
```

## À ne jamais faire

- Relancer `02_schema_boggle.sql` sur une base qui contient de vraies parties : il supprime et recrée le schéma `boggle`.
- Charger le jeu de test (identifiants 9001 à 9999) ou le jeu de volume (100001 et plus) sur la base de production.
- Supprimer un joueur qui a joué : son compte se désactive (`est_actif`), la clé étrangère de `participation` l'interdit.

## Retirer

| Script | Effet |
|---|---|
| `sql/03_nettoyage_donnees_test.sql` | Retire uniquement le jeu de test |
| `sql/05_nettoyage_volume.sql` | Retire uniquement le jeu de volume |
| `sql/05_suppression_index.sql` | Supprime les index du module |
| `sql/06_suppression_fonctions.sql` | Supprime les cinq fonctions |
