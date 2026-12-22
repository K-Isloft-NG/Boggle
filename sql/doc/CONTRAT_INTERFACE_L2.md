# Contrat d'interface du module L2 (base de données) avec le C (L1) et le PHP (L3)

Version du 23/11/2026 (mises à jour : dictionnaire français livré par le module Java, voir le point 8 de la section 5 ; constante politique_score ; colonnes adversaires et mots_trouves de parties_du_joueur, déployées le 23/11). Ce contrat est appliqué par le serveur PHP en production depuis le 23/11/2026 ; l'intégration complète des modules se fait au semestre 4. Les fonctions décrites sont dans `sql/06_fonctions.sql`.

## 1. Qui fait quoi

| Tâche | Module | Remarque |
|---|---|---|
| Construire la grille, valider un mot (dictionnaire, chemin), résoudre, calculer les points | C (L1) | Exécutables grid_build, dictionnary_lookup, grid_path, solve, score. Le score reste dans le C. |
| Orchestrer la partie, assembler le JSON, appeler la base | PHP (L3) | Sérialise le résultat de la partie en JSON. |
| Stocker, relire, afficher, classer, contrôler la cohérence | SQL (L2) | Aucun calcul de points en SQL. |
| Fournir les dictionnaires et insérer la ligne boggle.dictionnaire | Java (module dictionnaires) | Décision du 12/11/2026 : le module Java insère lui-même la ligne (code de langue, libellé, version, nombre de mots). Une ligne par dictionnaire et par version. |

## 2. Ce que le PHP appelle

Toutes les fonctions sont dans le schéma boggle. Les noms de colonnes de sortie font partie du contrat : ne pas les renommer sans prévenir.

- Retrouver l'identifiant du dictionnaire à utiliser (en attendant, requête simple, voir le point 8 de la section 5) :
  SELECT id_dictionnaire FROM boggle.dictionnaire WHERE code_langue = :langue ORDER BY version DESC LIMIT 1;
- Enregistrer une partie (terminée ou non, voir le point 4 de la section 5) :
  SELECT boggle.enregistrer_partie(:id_dictionnaire, :statut, :date_debut, :date_fin, :donnees::jsonb);
  Renvoie l'id de la partie. La fonction crée aussi les lignes de participation et, pour une partie terminée, écrit elle-même resultat.classement. Le PHP ne calcule pas le classement.
- Afficher une partie : SELECT * FROM boggle.afficher_partie(:id_partie);
  Une ligne par proposition, avec joueur (pseudo), grille en texte, chemin en texte, rang et score.
- Classement d'une partie : SELECT * FROM boggle.classement_partie(:id_partie);
- Tableau de bord d'un joueur : SELECT * FROM boggle.parties_du_joueur(:id_utilisateur);
  Colonnes : id_partie, statut, date_debut, score, rang, nb_joueurs, adversaires (pseudos des autres joueurs séparés par une virgule, NULL si le joueur était seul), mots_trouves (propositions valides du joueur). Les deux dernières colonnes sont déployées sur Neon, branche production, depuis le 23/11/2026.
- Contrôle de cohérence (outil de diagnostic, pas d'usage courant) : SELECT * FROM boggle.controler_partie(:id_partie);

Remarques PHP (PDO) :
- Passer le JSON comme chaîne et le convertir par ::jsonb dans la requête, avec json_encode côté PHP (JSON_UNESCAPED_UNICODE, JSON_THROW_ON_ERROR).
- Les entiers sont des entiers (id_utilisateur, indices de chemin) : ne pas les envoyer sous forme de chaînes dans le JSON.
- Les opérateurs JSON contenant un point d'interrogation (?, ?|, ?&) entrent en conflit avec les paramètres positionnels de PDO : utiliser des paramètres nommés et les fonctions jsonb_exists, jsonb_exists_any, jsonb_exists_all, ou doubler le caractère (??).
- Les fonctions renvoient des lignes : utiliser fetchAll, pas exec.

## 3. Construction du JSON (champ par champ)

| Champ | Qui le fournit | D'où il vient |
|---|---|---|
| version_format | PHP | Constante : 1 |
| config.lignes, config.colonnes | PHP | Paramètres de grid_build |
| config.duree_s | PHP | Réglage de la partie |
| config.taille_min_mot | PHP | Paramètre de solve |
| config.politique_score | PHP | Constante "classique" (barème du 19/11). Valeur informative : la base ne la contrôle pas, le barème est appliqué par l'exécutable score du moteur C. |
| grille | PHP | Sortie de grid_build : tableau de chaînes, une case par élément (« QU » est une seule case) |
| solutions | PHP | Sortie de solve (optionnel) |
| joueurs[].id_utilisateur | PHP | Compte connecté (public.php_utilisateurs.id) |
| joueurs[].propositions[].mot | PHP | Saisie du joueur, en majuscules sans accent |
| .chemin | PHP | Sortie de grid_path (indices de cases, base 0, ligne par ligne), ou null si le mot n'est pas dans la grille |
| .t_ms | PHP | Millisecondes écoulées depuis le début de la partie |
| .valide, .points, .motif_rejet | PHP, à partir du C | valide si le mot est dans la grille (grid_path) et dans le dictionnaire (dictionnary_lookup) et assez long et non répété ; points donnés par score ; motif parmi absent_grille, absent_dictionnaire, trop_court, doublon |
| joueurs[].score | PHP | Somme des points des propositions valides (la base le vérifie) |
| resultat.classement | Base | Écrit par enregistrer_partie, ne pas le fournir |

Règle : la base ne devine rien. Si le score d'un joueur diffère de la somme de ses points, controler_partie le signale.

## 4. Déroulement d'une partie

1. Le PHP appelle grid_build pour obtenir la grille et, si besoin, solve pour les solutions.
2. À chaque mot proposé, le PHP appelle grid_path (chemin), dictionnary_lookup (dictionnaire) et applique les règles de longueur et de doublon, puis score pour les points.
3. À la fin du temps, le PHP assemble le JSON de la partie et appelle enregistrer_partie.
4. Si la partie s'arrête avant la fin (joueur parti, partie annulée), le PHP appelle quand même enregistrer_partie avec le statut correspondant et le JSON partiel déjà construit, pour garder la trace de la partie.
5. L'affichage de la partie terminée, le classement et le tableau de bord passent par les fonctions d'affichage ci-dessus.

## 5. Points à trancher avant l'intégration

1. Tranché le 19/11/2026 (Journal des décisions, module Global) : barème calculé par l'exécutable score du moteur C, selon la longueur du mot en lettres : 3 ou 4 lettres 1 point, 5 lettres 2, 6 lettres 3, 7 lettres 5, 8 et plus 11, moins de 3 lettres 0. La base stocke les points et vérifie la somme, elle ne les calcule pas. Les points de la base de test sont illustratifs.
2. Tranché le 12/11/2026 : la ligne boggle.dictionnaire est insérée par le module Java. Le script de test du SQL (id 9001 et 9002) reste réservé aux tests.
3. Dates : le PHP fournit date_debut et date_fin ; la base fixe date_creation (le plus petit de maintenant et de date_debut).
4. Tranché le 12/11/2026 : les parties non terminées sont enregistrées, pour garder la traçabilité de toutes les parties jouées par un joueur, même quand elles ne vont pas à leur terme (comme l'historique d'un jeu en ligne qui montre une partie quittée). Une partie commencée puis abandonnée prend le statut « annulee » (voir le point 6).
5. Hébergement : les scripts sont exécutés sur la base Neon après vérification de la branche visée. Les données de test et de volume ne vont pas en production.
6. Partie commencée puis abandonnée : le schéma actuel le permet déjà. Le statut « annulee » accepte une date_debut et une date_fin (seuls « en_attente » interdit date_debut, et « en_attente » ou « en_cours » interdisent date_fin). Une partie quittée en cours de route s'enregistre donc avec le statut « annulee », sa date_debut réelle, une date_fin égale au moment de l'abandon et le JSON partiel. Aucun changement de schéma n'est nécessaire.
7. Tranché le 12/11/2026 : un joueur qui quitte une partie à plusieurs pendant que les autres la terminent reste dans joueurs avec les propositions déjà faites. Le PHP ajoute une clé facultative abandon_t_ms (entier, millisecondes depuis le début de la partie) sur ce joueur. La base l'affiche (dernière colonne de afficher_partie) et la contrôle (contrôle 11 de controler_partie : entier entre 0 et duree_s x 1000, aucune proposition après cet instant). Elle ne sert ni au score ni au rang.
8. Appliqué le 17/11/2026 : le module Java fournit le script dictionnaire_fr.sql, qui insère une seule ligne dans boggle.dictionnaire (code_langue fr, libellé Français (Wiktionnaire), version 20261115 = date du dump, nb_mots = nombre de lignes de words.txt, soit des formes normalisées, environ 1,55 million). L'identifiant vient de la séquence ; le script finit par ON CONFLICT (code_langue, version) DO NOTHING : le rejouer ne crée pas de doublon. Compatible avec le schéma (contraintes vérifiées le 17/11). Les fonctions stockées ne choisissent jamais un dictionnaire par langue : le PHP passe l'identifiant à enregistrer_partie, et afficher_partie le retrouve par jointure. Les jeux de test et de volume (ids 9001, 9002, 100001, 100002) ne sont pas touchés par ce script, et leurs scripts de nettoyage ne suppriment que leurs propres identifiants. Le dictionnaire contient des mots de 1 ou 2 lettres, des noms propres et des sigles : la longueur minimale d'un mot est une règle de jeu (config.taille_min_mot, motif trop_court), pas une règle du dictionnaire. Chargé sur Neon le 18/11/2026 : branche dev, puis production (identifiant 1 en production).
