# JDict

JDict construit un dictionnaire hors ligne à partir d'un dump du Wiktionnaire français ou anglais, permet de chercher des définitions par index et produit les fichiers utilisés par le jeu Boggle.

## Prérequis

- JDK 17 ou plus récent. La compilation utilise `--release 17`.
- Maven 3.9.
- Environ 2 Go de mémoire pour construire le dictionnaire complet. L'option `-Xmx2g` fixe la taille maximale du tas Java.
- Assez d'espace pour le dump d'environ 890 Mo, le fichier `.dict` non compressé d'environ 330 Mo et son index.

## Compilation

Depuis le dossier `jdict`, sous Linux ou dans l'invite de commandes Windows (`cmd`) :

~~~text
mvn clean package
~~~

Le jar `target/jdict.jar` contient les classes du programme et ses dépendances d'exécution. Il se lance avec `java -cp target/jdict.jar` suivi du nom complet de la classe.

Pour lancer uniquement les tests :

~~~text
mvn test
~~~

## Récupérer le dump

1. Ouvrir la [page des dumps du Wiktionnaire français](https://dumps.wikimedia.org/frwiktionary/latest/).
2. Récupérer `frwiktionary-latest-pages-articles.xml.bz2`.
3. Placer ce fichier dans le dossier `jdict` pour suivre les commandes ci-dessous.

Le dump n'est pas fourni avec le code. Les définitions du Wiktionnaire sont distribuées sous licence CC BY-SA.

Pour le Wiktionnaire anglais, ouvrir la [page des dumps anglais](https://dumps.wikimedia.org/enwiktionary/latest/) et récupérer `enwiktionary-latest-pages-articles.xml.bz2`. Les définitions sont distribuées sous licence CC BY-SA.

## Programmes

Les commandes partent du dossier `jdict`. Les noms `definitions` et `definitions_z` désignent des chemins de base, sans `.dict` ni `.index`. Pour afficher les accents sous Windows, exécuter `chcp 65001` dans `cmd`.

Les sorties données en exemple proviennent de `mini-dump-fr.xml`. Pour les reproduire, utiliser ce fichier compressé en bzip2 à la place du dump complet.

### DictionaryMaker

Construit le fichier de définitions et son index à partir du dump bzip2 reçu sur l'entrée standard.

~~~text
Usage : DictionaryMaker <langue> <chemin sans extension>
~~~

La langue est `fr` pour le Wiktionnaire français et `en` pour le Wiktionnaire anglais.

**Linux**

~~~sh
java -Xmx2g -cp target/jdict.jar fr.univ_eiffel.DictionaryMaker fr definitions < frwiktionary-latest-pages-articles.xml.bz2
java -Xmx2g -cp target/jdict.jar fr.univ_eiffel.DictionaryMaker fr compressed:definitions_z < frwiktionary-latest-pages-articles.xml.bz2
java -Xmx2g -cp target/jdict.jar fr.univ_eiffel.DictionaryMaker en definitions_en < enwiktionary-latest-pages-articles.xml.bz2
~~~

**Windows, dans cmd**

~~~cmd
java -Xmx2g -cp target\jdict.jar fr.univ_eiffel.DictionaryMaker fr definitions < frwiktionary-latest-pages-articles.xml.bz2
java -Xmx2g -cp target\jdict.jar fr.univ_eiffel.DictionaryMaker fr compressed:definitions_z < frwiktionary-latest-pages-articles.xml.bz2
java -Xmx2g -cp target\jdict.jar fr.univ_eiffel.DictionaryMaker en definitions_en < enwiktionary-latest-pages-articles.xml.bz2
~~~

Dans PowerShell, passer la commande à `cmd` pour rediriger le fichier binaire sans conversion :

~~~powershell
cmd /c "java -Xmx2g -cp target\jdict.jar fr.univ_eiffel.DictionaryMaker fr definitions < frwiktionary-latest-pages-articles.xml.bz2"
~~~

`fr.univ_eiffel.DictionaryMaker` fournit le nom court de la commande et délègue à `fr.univ_eiffel.jdict.DictionaryMaker`, qui peut aussi être lancée directement.

- Sans préfixe, la commande écrit `definitions.dict` et `definitions.index`.
- Avec `compressed:definitions_z`, elle écrit `definitions_z.dict` avec zlib et `definitions_z.index`. Le préfixe ne figure pas dans les noms des fichiers.
- À la lecture, les commandes acceptent et retirent ce préfixe. L'en-tête du `.dict` indique le codec à employer. Pour lire tout le fichier compressé, il faut son `.index`.
- Les types anglais proviennent d'une liste fermée de titres reconnus et sont stockés en minuscules, par exemple `noun` et `proper noun`.

La sortie standard reste vide. La sortie d'erreur affiche `Pages lues : N` pendant la construction, puis le nombre de pages, d'entrées écrites et de positions indexées.

~~~text
Termine : 11 pages lues, 7 entrees ecrites
Index ecrit : 7 entrees
~~~

Codes de sortie : `0` si les deux fichiers sont écrits, `1` en cas d'erreur de lecture ou d'écriture, `2` si le nombre d'arguments, la langue ou le chemin est refusé.

### DictionarySearcher

Cherche une entrée dans le dictionnaire et l'affiche en JSON ou en YAML.

~~~text
Usage : DictionarySearcher <chemin sans extension> <mot | MOT | yaml:mot>
~~~

**Linux**

~~~sh
java -cp target/jdict.jar fr.univ_eiffel.jdict.DictionarySearcher definitions congres
java -cp target/jdict.jar fr.univ_eiffel.jdict.DictionarySearcher definitions CONGRES
java -cp target/jdict.jar fr.univ_eiffel.jdict.DictionarySearcher definitions yaml:plage
~~~

**Windows, dans cmd**

~~~cmd
java -cp target\jdict.jar fr.univ_eiffel.jdict.DictionarySearcher definitions congres
java -cp target\jdict.jar fr.univ_eiffel.jdict.DictionarySearcher definitions CONGRES
java -cp target\jdict.jar fr.univ_eiffel.jdict.DictionarySearcher definitions yaml:plage
~~~

Pour chercher dans le dictionnaire compressé, donner `definitions_z` ou `compressed:definitions_z` comme chemin de base.

- `congres` cherche le titre exact. Les accents et la casse du titre comptent.
- `CONGRES` cherche par forme normalisée et renvoie toutes les graphies qui partagent cette forme. Pour distinguer les modes, la commande vérifie si le mot est déjà totalement en majuscules.
- `yaml:` demande une sortie YAML. Le mode de recherche dépend du mot qui suit le préfixe.
- L'apostrophe droite `'` et l'apostrophe typographique `’` sont équivalentes dans la requête. Le résultat conserve l'apostrophe du titre.

La sortie standard contient les définitions trouvées en UTF-8. Les messages d'erreur et `Aucune entree trouvee` vont sur la sortie d'erreur.

`congres` :

~~~json
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}
~~~

`CONGRES` :

~~~jsonl
{"title":"Congrès","definitions":{"nom":["{{lexique|politique|fr}} Réunion des députés et sénateurs."]}}
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}
{"title":"congrès","definitions":{"nom":["Assemblée de représentants.","Réunion de spécialistes."]}}
~~~

`yaml:plage` :

~~~yaml
---
title: "plage"
definitions:
  "nom":
    - "[[étendue|Étendue]] de [[sable]] ou de [[galet]]s bordant un plan d’[[eau]]."
    - "{{lexique|mathématiques|fr}} Partie d’un tout constituant un sous-ensemble cohérent et contigu."
  "verbe":
    - "''Première personne du singulier de l’indicatif présent de'' [[plager]]."
    - "''Troisième personne du singulier de l’indicatif présent de'' [[plager]]."
~~~

Codes de sortie : `0` si la recherche a trouvé un résultat, `1` en cas d'erreur de fichier, `2` pour un mauvais nombre d'arguments, une requête vide ou un chemin invalide, `3` si aucun résultat ne correspond.

### InteractiveUI

Effectue plusieurs recherches dans la même session, avec une seule JVM et un dictionnaire ouvert une seule fois.

~~~text
Usage : InteractiveUI [--machine] <chemin sans extension>
~~~

Sous Linux :

~~~sh
java -cp target/jdict.jar fr.univ_eiffel.jdict.InteractiveUI definitions
~~~

Sous Windows, dans cmd, activer l'UTF-8 pour saisir les accents :

~~~cmd
chcp 65001
java -cp target\jdict.jar fr.univ_eiffel.jdict.InteractiveUI definitions
~~~

Le chemin accepte aussi le préfixe `compressed:`. L'en-tête détermine le format du dictionnaire.

~~~text
Commandes :
  mot          definitions du mot exact (JSON)
  MOT          toutes les formes de ce mot normalise (JSON)
  yaml:mot     meme recherche, resultat en YAML
  :help        affiche cette aide
  :quit        quitte (ou fin de l'entree)
~~~

Pour rejouer une session avec un fichier UTF-8, lancer `java -cp target/jdict.jar fr.univ_eiffel.jdict.InteractiveUI definitions < requetes.txt` depuis un shell Linux ou cmd. Sur le mini-dump, la session de test envoie `congres`, `CONGRES`, `yaml:plage`, `zebre`, `:aide`, `:help` puis `:quit`.

Premier résultat de cette session sur la sortie standard :

~~~json
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}
~~~

Les résultats et l'aide vont sur la sortie standard. L'accueil, l'invite et les diagnostics vont sur la sortie d'erreur. Un mot absent ou une erreur pendant une recherche n'interrompt pas la session.

Codes de sortie : `0` après `:quit` ou la fin de l'entrée, `1` en cas d'erreur d'ouverture ou d'entrée-sortie qui interrompt la session, `2` si le nombre d'arguments ou le chemin est invalide.

#### Utilisation par un programme

Avec `--machine` placé avant le chemin, la session n'affiche ni accueil, ni invite, ni message de fin. Après chaque requête non vide, le programme écrit une ligne vide sur la sortie standard et vide le tampon. Cette ligne marque la fin de la réponse.

- Un mot exact trouvé produit une ligne JSON puis une ligne vide.
- Une forme en majuscules produit une ligne JSON par graphie trouvée, puis une ligne vide.
- Un mot introuvable produit seulement une ligne vide. Le diagnostic reste sur la sortie d'erreur.

Les commandes `:help`, les erreurs de requête et les commandes inconnues reçoivent aussi une ligne vide de fin. Une ligne d'entrée vide ne produit aucune réponse. `:quit` termine la session sans marqueur supplémentaire.

Par exemple, sur le mini-dump, les requêtes `congres`, `CONGRES` puis `zebre` produisent sur la sortie standard :

~~~text
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}

{"title":"Congrès","definitions":{"nom":["{{lexique|politique|fr}} Réunion des députés et sénateurs."]}}
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}
{"title":"congrès","definitions":{"nom":["Assemblée de représentants.","Réunion de spécialistes."]}}


~~~

La dernière ligne vide est la réponse de `zebre`. La sortie d'erreur contient :

~~~text
Aucune entree trouvee
~~~

### NormalizedExtractor

Produit la liste des mots acceptés par le moteur de jeu.

~~~text
Usage : NormalizedExtractor <chemin sans extension> [types]
~~~

Le filtre facultatif reçoit des types séparés par des virgules. Une entrée est retenue si au moins un de ses types figure dans la liste. Par exemple, `"nom,verbe"` sélectionne les noms et les verbes.

**Linux**

~~~sh
java -cp target/jdict.jar fr.univ_eiffel.jdict.NormalizedExtractor definitions > words.txt
~~~

**Windows, dans cmd**

~~~cmd
java -cp target\jdict.jar fr.univ_eiffel.jdict.NormalizedExtractor definitions > words.txt
~~~

La sortie standard contient les mots. La sortie d'erreur affiche `Entrees lues : N` toutes les 500 000 entrées, puis le total d'entrées lues et de mots écrits.

~~~text
Termine : 7 entrees lues, 4 mots ecrits
~~~

Codes de sortie : `0` si l'export aboutit, même avec une liste vide, `1` en cas d'erreur de lecture ou d'écriture, `2` si le nombre d'arguments ou le chemin est invalide.

### CharTableMaker

Calcule les poids des lettres et des digrammes utilisés pour générer les grilles.

~~~text
Usage : CharTableMaker <chemin sans extension>
~~~

**Linux**

~~~sh
java -cp target/jdict.jar fr.univ_eiffel.jdict.CharTableMaker definitions > chartable.txt
~~~

**Windows, dans cmd**

~~~cmd
java -cp target\jdict.jar fr.univ_eiffel.jdict.CharTableMaker definitions > chartable.txt
~~~

La sortie standard contient la table. Le résumé va sur la sortie d'erreur :

~~~text
Termine : 7 entrees lues, 20 lignes ecrites
~~~

Codes de sortie : `0` si l'export aboutit, `1` en cas d'erreur de lecture ou d'écriture, `2` si le nombre d'arguments ou le chemin est invalide.

### SqlScriptMaker

Produit le script qui enregistre la langue et le nombre de mots utilisables dans la table `boggle.dictionnaire`.

~~~text
Usage : SqlScriptMaker <chemin sans extension> <fichier words.txt> <version AAAAMMJJ> <libelle>
~~~

L'outil compte les lignes non vides de `words.txt`. La version est la date du dump sur huit chiffres, au format `AAAAMMJJ`. Le libellé accepte jusqu'à 100 caractères et doit contenir au moins un caractère hors espaces. Éviter les caractères de contrôle dans le libellé.

**Linux**

~~~sh
java -cp target/jdict.jar fr.univ_eiffel.jdict.SqlScriptMaker definitions words.txt 20261115 "Francais (Wiktionnaire)" > dictionnaire_fr.sql
~~~

**Windows, dans cmd**

~~~cmd
java -cp target\jdict.jar fr.univ_eiffel.jdict.SqlScriptMaker definitions words.txt 20261115 "Francais (Wiktionnaire)" > dictionnaire_fr.sql
~~~

La sortie standard contient le script UTF-8. L'outil lit l'en-tête du fichier `.dict` et fonctionne sans index, y compris pour un dictionnaire compressé. Le résumé va sur la sortie d'erreur :

~~~text
Termine : script ecrit pour 4 mots
~~~

Codes de sortie : `0` si le script est écrit, `1` si le fichier de mots est vide ou si une lecture ou une écriture échoue, `2` si les arguments ou leur contenu sont refusés.

### DumpStatistics

Compte les pages de l'espace principal et les redirections, puis indique la longueur maximale du texte d'une page.

~~~text
fr.univ_eiffel.jdict.dump.DumpStatistics [xml] < fichier
~~~

Le flux entrant est un dump bzip2 par défaut. Avec `xml` comme premier argument, il s'agit d'un XML déjà décompressé. Le programme ne définit pas de message d'usage.

**Linux**

~~~sh
java -cp target/jdict.jar fr.univ_eiffel.jdict.dump.DumpStatistics < frwiktionary-latest-pages-articles.xml.bz2
~~~

**Windows, dans cmd**

~~~cmd
java -cp target\jdict.jar fr.univ_eiffel.jdict.dump.DumpStatistics < frwiktionary-latest-pages-articles.xml.bz2
~~~

La sortie standard contient trois lignes :

~~~text
pages: 11
redirections: 1
texte le plus long: 630
~~~

La durée en secondes et la progression (`Pages lues : N` toutes les 100 000 pages comptées) vont sur la sortie d'erreur. Codes de sortie : `0` si le dump est lu, `1` pour une erreur de lecture. En cas d'erreur, le message commence par `Erreur de lecture du dump :`.

## Formats des fichiers

### Définitions : .dict

La première ligne est un en-tête JSON en UTF-8 terminé par LF. `description` vaut `definition file`. `created_on` contient la date de création en UTC sous la forme `AAAAMMJJThhmmssZ`. `language` indique le code de langue.

En-tête ordinaire et exemple d'entrée du mini-dictionnaire :

~~~jsonl
{"description":"definition file","created_on":"20261210T134410Z","language":"fr"}
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}
~~~

Sans compression, chaque entrée est un objet JSON sur une seule ligne terminée par LF. `title` est le titre d'origine. `definitions` associe chaque type de mot à sa liste de définitions.

Avec zlib, l'en-tête ajoute le champ `compression`. Chaque entrée suivante est un flux zlib indépendant. L'index fournit la position du premier et du dernier octet de chaque flux. Il n'y a pas de séparateur après le flux.

~~~json
{"description":"definition file","created_on":"20261210T134412Z","language":"fr","compression":"zlib"}
~~~

### Index : .index

Les huit premiers octets contiennent `DICTINDX` en ASCII. Viennent ensuite les couples début et fin. Chaque position occupe quatre octets en ordre grand-boutiste. Les deux bornes sont inclusives. En mode texte, la fin inclut le LF de l'entrée.

L'index trie les titres par forme normalisée, puis selon l'ordre naturel des chaînes Java en cas d'égalité. Ainsi, `Congrès`, `congres` et `congrès` partagent leur clé mais gardent cet ordre entre eux.

Les 16 premiers octets de l'index non compressé du mini-dump donnent l'en-tête et le couple `(777, 883)` pour le titre `aujourd'hui` :

~~~text
44 49 43 54 49 4E 44 58 00 00 03 09 00 00 03 73
~~~

### Liste de mots : words.txt

Un mot par ligne, en lettres ASCII majuscules, du premier au dernier par ordre alphabétique. Chaque ligne se termine par LF et les doublons sont supprimés.

~~~text
CONGRES
PLAGE
POMME
TOUR
~~~

### Table des lettres : chartable.txt

Chaque ligne contient une lettre ou un digramme, un espace et un poids entier positif. Un digramme occupe une seule case de grille. Les occurrences restantes des lettres peuvent encore produire des cases simples. Dans cet extrait du mini-dump, `QU` et `U` figurent tous les deux :

~~~text
QU 45
U 771
~~~

### Script SQL

Le script insère la langue, le libellé, la version et le nombre de lignes non vides du fichier de mots. La clause `ON CONFLICT` évite d'ajouter un doublon pour la même langue et la même version. Les apostrophes du libellé sont doublées dans la chaîne SQL.

~~~sql
-- Dictionnaire de la langue fr, version 20261115, 4 mots.
-- Script genere par SqlScriptMaker.
INSERT INTO boggle.dictionnaire (code_langue, libelle, version, nb_mots)
VALUES ('fr', 'Francais (Wiktionnaire)', '20261115', 4)
ON CONFLICT (code_langue, version) DO NOTHING;
~~~

## Mesures sur le dump réel

Mesures des 16, 17 et 23 novembre et des 10 et 11 décembre 2026, sur le dump français du 15 novembre 2026 et sur le dernier dump anglais disponible en décembre 2026.

| Mesure | Valeur |
|---|---:|
| Pages lues | 6 976 931 |
| Entrées du dictionnaire | 2 037 085 |
| Taille du fichier .dict non compressé | 327 677 232 octets |
| Taille du fichier .index | 16 296 688 octets |
| Temps de construction | Environ 4 minutes |
| Recherche de CONGRES, lancement de la JVM compris | 109 à 128 ms |
| Même recherche dans le fichier compressé | 120 à 140 ms (temps équivalent) |
| Nombre de mots dans words.txt | 1 551 367 |
| Taille du fichier .dict compressé (`compressed:`) | 258 259 041 octets, soit 21,2 % de moins |
| Mots extraits du fichier compressé | identiques octet pour octet à ceux du fichier non compressé |
| Dictionnaire anglais : pages lues | 10 530 915 |
| Dictionnaire anglais : entrées | 1 406 713 |
| Dictionnaire anglais : taille du fichier .dict | 185 631 117 octets |
| Dictionnaire anglais : taille du fichier .index | 11 253 712 octets |
| Dictionnaire anglais : temps de construction | Environ 6 minutes |

## Architecture

Les classes qui lancent les commandes se trouvent à la racine du paquet `fr.univ_eiffel.jdict`. Elles traitent les arguments puis appellent les composants suivants.

| Paquet | Rôle |
|---|---|
| `dump` | Décompresse bzip2 et lit le XML en flux pour extraire les pages de l'espace principal. |
| `language` | Reconnaît les sections de langue et extrait les définitions du texte MediaWiki. |
| `model` | Représente une page, une entrée et l'en-tête d'un dictionnaire. |
| `store` | Sérialise, écrit, lit et indexe le dictionnaire et choisit le codec. |
| `build` | Assemble le dictionnaire et trie les positions pour son index. |
| `search` | Analyse la requête et cherche les positions par dichotomie. |
| `format` | Convertit le résultat en texte JSON ou YAML pour la console. |
| `text` | Normalise les titres, filtre les mots et retire le balisage utile au comptage. |
| `export` | Produit la liste de mots, la table de poids et le script SQL. |

### Points d'extension

1. **Ajouter une langue.** Suivre `EnglishExtractor` en étendant `AbstractWiktionaryExtractor` et en définissant les méthodes qui reconnaissent le titre de langue et les types de mots. Ajouter une association entre le code et l'extracteur dans la table `EXTRACTORS` de `LanguageExtractors`.
2. **Ajouter une compression.** Écrire un `EntryCodec` qui convertit une entrée dans les deux sens. Ajouter la branche correspondante dans `Codecs.forName`. Pour produire ce format, faire passer le même nom au codec et à l'en-tête lors de la construction.
3. **Ajouter un format de fichier ou de sortie.** Pour un index, implémenter `IndexWriter` et `IndexReader` puis les sélectionner dans `DictionaryMaker` et `DictionaryLookup.open`. Pour une sérialisation des définitions, implémenter `EntrySerializer`, la sélectionner dans le constructeur de dictionnaire et adapter les lecteurs au format correspondant. Pour un affichage, implémenter `EntryFormatter` et ajouter le choix dans `DictionarySearcher`.

## Choix de conception

- Le fichier `words.txt` accepte seulement les lettres A à Z. La normalisation développe Œ en OE et Æ en AE. Les formes avec espace, trait d'union, apostrophe ou chiffre sont écartées car une grille ne possède pas ces cases.
- La table compte les lettres dans les titres et les définitions après nettoyage du balisage. Une paire distincte est retenue si sa seconde lettre suit la première au moins 90 % du temps. Le poids d'une case est ramené à une échelle de 10 000, avec un minimum de 1.
- La dichotomie cherche la première position dont la clé est supérieure ou égale à la clé demandée. Elle parcourt ensuite les clés égales pour une recherche normalisée.
- `RandomAccessFile` permet d'accéder directement aux couples de positions pendant une recherche. Le fichier d'index n'est pas chargé en entier pour trouver un mot.
- La compression zlib utilise un `Deflater` par entrée. Le programme libère ensuite ses ressources natives avec `end()`.
- L'en-tête du `.dict` reste en clair. Le lecteur peut choisir le codec avant d'aborder les octets qui suivent.

## Tests

La suite contient 169 tests. La commande `mvn test` couvre notamment :

- la lecture du dump et l'extraction des définitions françaises ;
- la normalisation, le filtrage des mots, les poids et le script SQL ;
- le format binaire de l'index et les recherches exactes ou normalisées ;
- la compression, la validation des en-têtes et les fichiers tronqués ou corrompus ;
- les sorties et les codes de retour des commandes sur de petits dictionnaires.

Le dossier `src/test/resources` contient `mini-dump.xml`, `mini-dump-fr.xml`, `mini-dump-en.xml` et `mini-definitions-fr.dict`.

## Limites connues

- Le fichier `.dict` est limité à 2 Gio par les positions de fin stockées sur quatre octets.
- La construction mémorise et trie les clés et positions de l'index. La mémoire nécessaire augmente avec le nombre d'entrées.
- La lecture complète d'un dictionnaire compressé charge ses plages en mémoire pour les remettre dans l'ordre d'écriture.
- Le lecteur d'en-tête accepte au plus 4 096 octets avant le LF.
