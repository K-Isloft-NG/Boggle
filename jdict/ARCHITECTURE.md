# Architecture de JDict

## 1. Objectif et contraintes

JDict construit et consulte un dictionnaire hors ligne à partir d'un dump du Wiktionnaire.
Il extrait les définitions du français ou de l'anglais et produit aussi des fichiers pour le jeu Boggle.

Un dump peut peser plusieurs centaines de Mo même en bzip2. Pour limiter la mémoire nécessaire,
le XML est parcouru en flux et les définitions sont écrites à mesure qu'elles sont extraites.
La mémoire utilisée pendant cette phase dépend de la taille des pages traitées et des tampons.
Le tri de l'index demande en plus de garder une clé et une position par entrée.

Le même code s'exécute sous Windows et Linux à partir de Java 17.
Les interfaces dissocient le choix de la langue, le format de stockage et la compression.
Les fichiers sont utilisables sans service distant après la construction.

## 2. Vue d'ensemble

~~~text
CONSTRUCTION
  Dump bzip2 (entrée standard)
      |
      v
  DumpReader (Commons Compress puis StAX) ----> WikiPage
      |
      v
  LanguageExtractor (fr ou en) -------------> DictionaryEntry
      |
      v
  DefinitionFileWriter
      |-- EntrySerializer --> ligne JSON en UTF-8
      |-- EntryCodec -------> octets de l'entrée ----------> .dict
      |
      +--> IndexEntry --> IndexBuilder --> BinaryIndexWriter --> .index
                          tri par clé et titre

RECHERCHE
  Requête --> SearchQuery --> DictionaryLookup
                                |-- BinaryIndexReader ----> .index
                                |-- RandomEntryReader ----> .dict + codec
                                |
                                +--> EntryFormatter ------> JSON ou YAML

EXPORTS
  .dict (+ .index si compressé) --> DefinitionFileReader
                                    |-- NormalizedWordExporter --> words.txt
                                    +-- CharTableBuilder -------> chartable.txt
  Métadonnées du .dict + words.txt --> SqlScriptMaker / SqlScriptWriter --> SQL
~~~

`DictionarySearcher` exécute une requête. `InteractiveUI` réutilise le même `DictionaryLookup`
pour une session entière. Les exports parcourent les entrées dans leur ordre d'écriture.
Le script SQL a seulement besoin de la langue de l'en-tête et du nombre de lignes de mots.

## 3. Paquets

### `fr.univ_eiffel`

| Classe | Rôle |
|---|---|
| `DictionaryMaker` | Délègue la commande à la classe du même nom dans `fr.univ_eiffel.jdict`. |

### `fr.univ_eiffel.jdict`

| Classe | Rôle |
|---|---|
| `DictionaryMaker` | Relie la lecture du dump, l'extraction et l'écriture du dictionnaire et de l'index. |
| `DictionarySearcher` | Exécute une requête et choisit le format de la réponse. |
| `InteractiveUI` | Traite les requêtes et les commandes d'une session sur les flux standard. |
| `NormalizedExtractor` | Exporte les mots admissibles dans le jeu, avec un filtre facultatif par type. |
| `CharTableMaker` | Calcule et exporte les poids des lettres et des digrammes. |
| `SqlScriptMaker` | Lit la langue et compte les mots avant de produire le script SQL. |

### `fr.univ_eiffel.jdict.dump`

| Classe | Rôle |
|---|---|
| `DumpReader` | Décompresse bzip2 et lit les pages de l'espace principal avec StAX. |
| `DumpStatistics` | Compte les pages et les redirections et mesure la longueur maximale du texte. |

### `fr.univ_eiffel.jdict.language`

| Type | Rôle |
|---|---|
| `LanguageExtractor` | Définit l'extraction d'une entrée facultative pour une page. |
| `AbstractWiktionaryExtractor` | Parcourt les titres et les lignes de définition dans la section de langue. |
| `FrenchExtractor` | Reconnaît les modèles MediaWiki qui introduisent la langue et les types français. |
| `EnglishExtractor` | Reconnaît `English` et les titres anglais de parties du discours. |
| `LanguageExtractors` | Associe les codes `fr` et `en` à leurs extracteurs. |

### `fr.univ_eiffel.jdict.model`

| Type | Rôle |
|---|---|
| `WikiPage` | Contient le titre et le texte MediaWiki d'une page. |
| `DictionaryEntry` | Contient le titre et les définitions regroupées par type de mot. |
| `DefinitionFileHeader` | Porte la description, la date, la langue et le nom du codec. |
| `DictionaryFormatException` | Signale qu'une donnée lue ou écrite ne respecte pas le format attendu. |

### `fr.univ_eiffel.jdict.build`

| Type | Rôle |
|---|---|
| `DictionaryBuilder` | Transmet chaque entrée extraite à l'écrivain et collecte sa position. |
| `DictionaryBuilder.BuildReport` | Indique les nombres de pages lues et d'entrées écrites. |
| `IndexBuilder` | Calcule les clés une fois et trie les positions avant l'écriture de l'index. |

### `fr.univ_eiffel.jdict.store`

| Type | Rôle |
|---|---|
| `DictionaryLocation` | Sépare le préfixe éventuel du chemin de base et donne les chemins des deux fichiers. |
| `EntrySerializer`, `JsonEntrySerializer` | Définissent et réalisent la sérialisation des entrées et de l'en-tête. |
| `EntryCodec`, `PlainCodec`, `ZlibCodec` | Convertissent les octets UTF-8 d'une entrée vers et depuis son format de stockage. |
| `Codecs` | Associe un nom de compression à son codec. |
| `DefinitionFileWriter` | Écrit l'en-tête et les entrées et calcule les positions en octets. |
| `DefinitionHeaderReader` | Lit uniquement la première ligne et valide les champs attendus. |
| `DefinitionFileReader` | Parcourt les entrées dans l'ordre où elles ont été écrites. |
| `RandomEntryReader` | Accède directement aux octets d'une entrée et décode sa ligne. |
| `IndexWriter`, `BinaryIndexWriter` | Écrivent les couples de positions déjà triés. |
| `IndexReader`, `BinaryIndexReader` | Donnent la taille de l'index et permettent de lire un couple à la demande. |
| `IndexEntry`, `EntryRange` | Représentent des bornes inclusives, avec le titre pendant la construction. |
| `IndexOrder` | Compare les clés normalisées, puis les titres. |

### `fr.univ_eiffel.jdict.search`

| Type | Rôle |
|---|---|
| `SearchQuery` | Repère le préfixe YAML, le mode de comparaison et les variantes d'apostrophes. |
| `DictionaryLookup` | Trouve les positions par dichotomie et restitue les lignes JSON correspondantes. |

### `fr.univ_eiffel.jdict.format`

| Type | Rôle |
|---|---|
| `EntryFormatter` | Convertit une ligne JSON en texte prêt à afficher. |
| `JsonEntryFormatter` | Restitue la ligne d'origine suivie de LF. |
| `YamlEntryFormatter` | Écrit un document YAML par entrée avec les types dans l'ordre alphabétique. |

### `fr.univ_eiffel.jdict.text`

| Classe | Rôle |
|---|---|
| `TextNormalizer` | Retire les diacritiques, met en majuscules et développe deux ligatures. |
| `BoggleWordFilter` | Vérifie qu'une forme normalisée contient exclusivement des lettres de A à Z. |
| `WikiMarkupStripper` | Retire les modèles et garde le texte visible des liens pour compter les lettres. |
| `ConsoleMessages` | Convertit les diagnostics variables en ASCII pour l'affichage. |

### `fr.univ_eiffel.jdict.export`

| Type | Rôle |
|---|---|
| `NormalizedWordExporter` | Filtre les types et écrit les formes normalisées, triées et sans doublon. |
| `CharTableBuilder` | Compte les occurrences et calcule les poids des cases. |
| `CharWeight` | Associe une lettre ou un digramme à un poids entier positif. |
| `SqlScriptWriter` | Valide les paramètres et produit l'insertion rejouable dans `boggle.dictionnaire`. |

## 4. Construction d'un dictionnaire

1. `DictionaryMaker` choisit l'extracteur par `LanguageExtractors.forCode` et obtient les chemins par
   `DictionaryLocation.parse`. Le préfixe `compressed:` demande zlib à la création.
2. `DumpReader.fromBzip2` ouvre le flux compressé. `forEachPage` parcourt les événements XML avec StAX
   et transmet les pages de l'espace 0 une à une. Chaque page contient le titre et le texte de la révision.
3. `DictionaryBuilder.build` transmet la page à l'extracteur. Le parcours partagé ignore les redirections,
   retient les lignes de définition dans la section de la langue et regroupe leur contenu par type de mot.
4. Si une entrée existe, `DefinitionFileWriter.write` sérialise son JSON, le convertit en UTF-8 et applique
   le codec avant d'écrire. Le compteur d'octets calcule le début et la fin de la plage.
5. `IndexBuilder.add` conserve le titre et les positions avec la clé calculée par `TextNormalizer`.
   Le corps des définitions est déjà dans le fichier. Le suivi de la construction s'affiche sur la sortie
   d'erreur toutes les 100 000 pages transmises au constructeur.
6. Après fermeture du fichier de définitions, `IndexBuilder.sortedEntries` trie les positions en mémoire
   au moyen d'`IndexOrder.compare`. `BinaryIndexWriter.write` écrit les couples dans cet ordre. Chaque paire
   indexée pointe ainsi vers une entrée restée à sa place dans le `.dict`.

Le parcours complet utilise `DefinitionFileReader.forEachEntry`. Sans compression, il lit le fichier ligne
par ligne. Avec zlib, il récupère les plages dans l'index, les trie par octet de début, puis lit chaque bloc.
L'export des mots conserve un `TreeSet` pour trier et dédupliquer les formes. La table de lettres accumule
les occurrences des lettres et des paires avant le calcul des poids.

## 5. Formats de fichier

### Définitions

La première ligne du `.dict` est toujours un objet JSON en UTF-8 terminé par LF.
`created_on` est une date UTC de la forme `AAAAMMJJThhmmssZ`.
Exemple de fichier sans compression, avec sa première ligne et une entrée du mini-dump.

~~~jsonl
{"description":"definition file","created_on":"20261210T134410Z","language":"fr"}
{"title":"congres","definitions":{"nom":["''Pluriel de'' [[congre#fr|congre]]."]}}
~~~

`title` garde la graphie de la page. `definitions` associe les types à leurs listes de définitions
dans l'ordre rencontré par l'extracteur. Les marques MediaWiki restent dans les définitions.
`PlainCodec` ajoute un LF après chaque entrée. Pour zlib, l'en-tête ajoute `"compression":"zlib"`
et chaque entrée est un bloc indépendant, sans séparateur après le bloc.

### Index

Les huit premiers octets contiennent `DICTINDX` en ASCII. Viennent ensuite les couples
début et fin, en entiers signés de 32 bits écrits en ordre grand-boutiste. Les bornes sont inclusives.
La première compte depuis l'octet zéro du `.dict`, en-tête compris. En clair, la dernière inclut le LF.
La paire au rang `i` dans l'index commence à l'octet `8 + 8*i`.

Sur le mini-dump français sans compression, les 16 premiers octets donnent la signature et la
plage du titre `aujourd'hui`. `00 00 03 09` vaut 777 et `00 00 03 73` vaut 883.

~~~text
44 49 43 54 49 4E 44 58  00 00 03 09  00 00 03 73
~~~

Les couples sont triés par clé normalisée, puis par titre dans l'ordre naturel de `String`.
On trouve donc `Congrès`, `congres` puis `congrès` pour la clé `CONGRES`.
Les octets de l'index contiennent les positions. La clé et le titre sont retrouvés à partir du `.dict`.

## 6. Recherche

`SearchQuery.parse` enlève le préfixe `yaml:` s'il est présent. `variants` donne le mot saisi,
sa version avec des apostrophes droites et sa version avec des apostrophes courbes, sans doublon.
`TextNormalizer` décompose les caractères en NFD, supprime les marques diacritiques, met en
majuscules avec `Locale.ROOT` et remplace Œ par OE et Æ par AE.

Pour chaque variante, `DictionaryLookup.lowerBound` trouve la première position dont la clé
ou le couple clé-titre atteint la valeur recherchée. À chaque comparaison,
`BinaryIndexReader.range` donne les bornes, puis `RandomEntryReader.readTitle` lit le titre
de l'entrée correspondante. `RandomAccessFile` permet d'atteindre les octets directement.

- **Mot exact**, par exemple `congres`. La comparaison utilise la clé puis le titre d'origine.
  La position trouvée est retenue si le titre correspond exactement à la variante recherchée.
- **Mot déjà en majuscules**, par exemple `CONGRES`. La comparaison utilise seulement la clé.
  À partir de la borne inférieure, la recherche avance tant que cette clé est identique.

La dichotomie effectue O(log n) lectures d'index pour chacune des variantes, chacune avec une
lecture d'entrée pour comparer le titre. Il faut ensuite lire les entrées du groupe de clés égales
en mode normalisé et relire le JSON des résultats. Les positions trouvées sont dédupliquées et
restituées dans l'ordre de l'index. Le formateur JSON garde les lignes telles qu'elles ont été stockées.
Le formateur YAML trie les noms de type et conserve l'ordre des définitions dans chaque type.

## 7. Compression

`ZlibCodec` utilise un `Deflater` et un `Inflater` par bloc et libère leurs ressources avec `end()`.
Les deux positions de l'index suffisent pour lire un bloc précis et le décompresser.
La présence possible de LF à l'intérieur d'un bloc binaire explique la délimitation par positions.

`DefinitionHeaderReader` s'arrête au premier LF pour lire l'en-tête. `Codecs.forName` choisit alors
le codec avant le décodage des entrées. L'absence du champ `compression` sélectionne `none`.
Le préfixe du chemin sert à la création. À l'ouverture, l'en-tête décrit les octets à lire.

Sur le dump français mesuré, le `.dict` passe de 327 677 232 à 258 259 041 octets,
soit **21,2 % de réduction**. Une entrée courte bénéficie de peu de répétitions internes
et chaque bloc ajoute son propre encadrement zlib. Les répétitions entre deux entrées
ne sont pas partagées. Ce découpage permet en échange de lire une entrée seule.

## 8. Mode interactif

`InteractiveUI` ouvre le dictionnaire et l'index une seule fois. La session lit les requêtes
en UTF-8 et réutilise `DictionaryLookup`. Les résultats et l'aide vont sur la sortie standard.
En mode interactif, l'accueil, l'invite et la fin de session vont sur la sortie d'erreur avec
les diagnostics. `:quit` et la fin de l'entrée ferment la session.

`--machine`, placé avant le chemin, retire l'accueil, l'invite et le message de fin.
Une ligne vide écrite sur la sortie standard marque la fin de chaque réponse, y compris si
le mot est introuvable, si la requête est invalide ou si la commande est inconnue.
La sortie standard est vidée après le marqueur. Une ligne d'entrée vide est ignorée,
et `:quit` termine sans marqueur supplémentaire.

Un service peut garder cette JVM lancée, envoyer une requête par ligne puis lire jusqu'à la
ligne vide. Les diagnostics sur la sortie d'erreur restent disponibles sans faire partie du résultat.

## 9. Points d'extension

**Langue.** `EnglishExtractor` illustre l'ajout d'une langue. La classe étend
`AbstractWiktionaryExtractor` et renseigne `languageCode`, `isLanguageHeading` et `wordTypeOf`.
Elle normalise les titres anglais de parties du discours en retirant le suffixe numérique
et en mettant le type reconnu en minuscules. Ajouter une autre langue revient à créer son
extracteur puis à inscrire son code dans la table `EXTRACTORS` de `LanguageExtractors`.

**Compression.** Écrire un `EntryCodec` qui sait encoder et décoder une entrée indépendante.
Enregistrer son nom dans `Codecs.forName` pour les lecteurs. Dans `DictionaryMaker`, choisir
le même nom pour le codec d'écriture et le champ `compression` de `DefinitionFileHeader`.
Le choix de création actuel propose le stockage en clair ou zlib.

**Format de sortie.** Écrire un `EntryFormatter` à partir de la ligne JSON déjà lue.
Ajouter la reconnaissance du format dans `SearchQuery`, puis le choix du formateur dans
`DictionarySearcher` et `InteractiveUI`. Pour changer le format de stockage, utiliser
`EntrySerializer` à l'écriture et adapter `DefinitionFileReader` et `RandomEntryReader`.
Pour un autre index, l'écriture et la lecture passent par `IndexWriter` et `IndexReader`,
sélectionnés par les points qui ouvrent ces fichiers.

## 10. Choix de conception

- **StAX et Apache Commons Compress.** Commons Compress fournit le flux bzip2 au lecteur StAX,
  inclus dans le JDK. StAX avance par événements XML et évite de garder un arbre du dump en mémoire.
- **org.json.** La bibliothèque valide et lit les objets et tableaux JSON. `JsonEntrySerializer`
  écrit les champs dans un ordre défini et garde les accents visibles dans les lignes produites.
- **Records et classes finales.** Les records regroupent les données avec leurs accesseurs,
  par exemple le titre et les définitions. `DictionaryEntry` copie la table et ses listes.
  Les classes concrètes finales rendent explicites les endroits où l'héritage est prévu.
- **Octets indépendants du système.** UTF-8 est indiqué explicitement pour le XML, les définitions,
  les recherches et le script SQL. Les exports du jeu utilisent US-ASCII.
  Le LF (`\n`) est écrit explicitement, pour que les positions restent stables sous Windows et Linux.
- **Diagnostics.** Les commandes écrivent leurs diagnostics usuels en ASCII et utilisent
  `ConsoleMessages.ascii` pour les textes variables. Les accents restent dans les définitions.
- **Exports du jeu.** La liste accepte seulement A à Z après normalisation. Pour la table, un digramme
  de lettres distinctes est retenu si sa seconde lettre suit la première dans au moins 90 % de ses
  occurrences. Les occurrences utilisées par le digramme sont retranchées du compte des deux lettres
  avant de pondérer les cases sur 10 000, avec un minimum de 1.

## 11. Tests

Les 169 tests JUnit vérifient la lecture du dump, la sélection des pages et des types de mots
français et anglais, la normalisation, le filtrage des mots, les poids et la génération du SQL.
Ils couvrent aussi les bornes de l'index, la dichotomie, la lecture zlib, les en-têtes et entrées
invalides, les recherches JSON et YAML et les sorties des commandes, y compris les deux modes
de la session interactive.

`src/test/resources` contient `mini-dump.xml`, `mini-dump-fr.xml`, `mini-dump-en.xml` et
`mini-definitions-fr.dict`. Les petits fichiers permettent de vérifier les positions et les octets
attendus. La compilation et la suite de tests sont vérifiées sous Windows et sous Ubuntu via WSL.
Le test Windows avec un encodage par défaut ISO-8859-1 vérifie l'usage des encodages explicites.

## 12. Limites connues

- Les positions signées sur quatre octets limitent la taille du `.dict` à 2 Gio.
- Le tri de l'index conserve en mémoire les clés et les positions de toutes les entrées.
- La lecture complète d'un dictionnaire zlib a besoin de l'index et conserve ses plages pour
  les trier dans l'ordre d'écriture. La lecture aléatoire accède à une plage à la fois.
- La première ligne du `.dict` est limitée à 4 096 octets avant LF.
- L'extraction traite le français et l'anglais, dans l'espace principal et pour les titres
  de section reconnus. Elle garde le balisage des définitions. `WikiMarkupStripper` retire
  une partie de ce balisage pour compter les lettres.
- Les exports de mots écartent les graphies dont la forme normalisée contient une apostrophe,
  un trait d'union, un espace, un chiffre ou un caractère hors de A à Z. Ces graphies restent
  consultables dans le dictionnaire.
