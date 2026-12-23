# Note de sécurité : module PHP-Web de Boggle

Périmètre : site PHP (comptes, connexion, récupération de mot de passe, profil, historique, droits sur les données personnelles, parties contre le moteur C, salons d'attente, discussion), hébergé sur Render (région Francfort) avec PostgreSQL sur Neon (région Francfort). Le jeu et les salons ne sont actifs que si la variable `JEU_ACTIVE` vaut `1` ; sans elle, leurs pages répondent « Page introuvable ».

## Protections en place

| Risque | Protection en place |
| --- | --- |
| Injection SQL | Requêtes préparées PDO sans émulation (`ATTR_EMULATE_PREPARES` désactivé). Aucune saisie concaténée dans du SQL. |
| XSS | Échappement des sorties avec `e()`, y compris dans les fragments HTML des salons et de la discussion produits côté serveur. Politique CSP `default-src 'self'` : aucun script ni style en ligne, JavaScript dans des fichiers dédiés, polices hébergées localement. |
| CSRF | Jeton aléatoire lié à la session, vérifié de façon centralisée pour toute requête POST. |
| Sessions | Mode strict, cookies uniquement (cookie `boggle_session`), `HttpOnly`, `SameSite=Lax`, `Secure` en HTTPS, identifiant régénéré à la connexion. En-tête HSTS d'un an en HTTPS. À chaque page privée, le compte est contrôlé : une session dont le compte a été supprimé ou désactivé est fermée (réponse 503 si le contrôle est impossible). |
| Mots de passe | `password_hash` (bcrypt) et `password_verify`. Au moins 12 caractères dont une minuscule, une majuscule, un chiffre et un caractère spécial, 72 octets au maximum (limite de bcrypt, algorithme de `PASSWORD_DEFAULT`). Le changement de mot de passe exige l'ancien. |
| Énumération de comptes | Message d'erreur unique à la connexion, vérification factice si le compte n'existe pas, message identique à la réinitialisation quel que soit le résultat. |
| Force brute | 5 échecs par adresse e-mail et 20 par IP sur 15 minutes (réponse 429). E-mail et IP conservés uniquement sous forme d'empreinte HMAC-SHA256, purgés après 1 heure. |
| Création et récupération de compte | Inscription réservée aux adresses universitaires. Jeton de réinitialisation aléatoire de 32 octets, seul son hachage SHA-256 est stocké, validité de 30 minutes, usage unique, anciens jetons du compte supprimés à chaque nouvelle demande ; au plus un courriel par compte toutes les 5 minutes. |
| Envoi des courriels | API relais d'envoi en production (aucun envoi SMTP direct). Clé dans la variable d'environnement `RELAY_API_KEY`, jamais dans le dépôt. Destinataire limité aux domaines universitaires, lien construit à partir de `APP_URL` (le relais refuse tout lien hors de l'adresse déclarée), délai de 10 secondes, aucune relance. Journal du relais sans adresse, lien ni clé. |
| Contrôle d'accès | Routage par liste blanche (page, méthode HTTP, public ou privé), aucune inclusion de fichier dérivée de la saisie. L'identifiant du joueur vient toujours de la session, jamais d'un paramètre. |
| Discussion | Lecture et envoi réservés aux membres du salon, contrôlés côté serveur ; à la lecture, un non-membre reçoit la même réponse qu'un salon inexistant. Message de 1 à 300 caractères (longueur contrôlée par le formulaire, en PHP et par la colonne SQL), caractères de contrôle refusés en PHP. 5 messages au plus par période de 10 secondes et par joueur, sous verrou `SELECT ... FOR UPDATE` du salon. |
| Moteur C | Exécutables lancés sans shell (`proc_open` avec un tableau d'arguments), liste blanche de 5 programmes, arguments validés, délai maximal de 5 secondes avec arrêt forcé, codes de retour vérifiés, détail technique réservé aux journaux. Image Docker en deux étapes : image finale sans sources ni compilateur. |
| Secrets et configuration | Variables d'environnement en production, fichier `.env.local` ignoré par Git en local, l'application refuse de démarrer s'il manque une variable obligatoire. PHP de production (`display_errors` et `expose_php` désactivés), Apache sans version ni signature, seul `public/` est exposé. |
| En-têtes HTTP | CSP, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`. |
| Données personnelles | Le profil public n'affiche jamais l'adresse e-mail. Erreurs affichées sans trace technique ; les journaux du relais et du moteur n'écrivent ni mot de passe, ni clé, ni adresse, ni lien. Pages Confidentialité et Mentions légales (finalités, bases légales, durées, destinataires, droits). Export des données en JSON et suppression du compte depuis le profil (mot de passe demandé) : pseudo, adresse et messages effacés, parties conservées sous le nom « Ancien joueur ». Comptes conservés jusqu'à suppression par le joueur et au plus tard le 31 août 2027 ; salons fermés depuis plus de 30 jours supprimés avec leurs messages. |

## Contrôles réalisés

- Parcours testé sur le site en ligne : création de compte (cas valides et invalides), connexion réussie et refusée, déconnexion, accès direct à une page privée sans session, réinitialisation par courriel reçu via le relais (lien valide, lien déjà utilisé, adresse inconnue).
- Salons et discussion testés avec deux comptes : un non-membre ne voit ni la discussion ni les messages, du HTML ou un script saisi s'affiche comme du texte, le sixième message en 10 secondes est refusé, un visiteur non connecté est renvoyé à l'accueil.
- Scripts de test PHP des services rejoués avant chaque livraison, vérification de la syntaxe de tous les fichiers, aucun `var_dump` ni `phpinfo` dans le code, dépôt sans mot de passe ni clé.

## Limites connues et suite

- Base de données : rôle PostgreSQL dédié aux droits minimaux (le rôle actuel est propriétaire de la base), sauvegardes et procédure de migration.
- Courriels : seuls les comptes en adresse universitaire reçoivent un message, donc l'inscription leur est réservée ; le temps de réponse de la réinitialisation peut laisser deviner qu'un compte universitaire existe.
- Limitation de débit : en place pour la connexion, la discussion et la demande de réinitialisation (frein d'un courriel par 5 minutes, que deux demandes simultanées peuvent contourner) ; à étendre à l'inscription et aux routes interrogées toutes les 2 secondes ; adresse IP du client à fiabiliser derrière le proxy de l'hébergeur.
- Sessions : pas d'expiration sur inactivité, pas de double authentification applicative (activée sur GitHub, Render et Neon), pas de refus des mots de passe déjà compromis, HSTS sans préchargement.
- Anonymisation : à la suppression du compte, l'identifiant technique et la date de création restent en base, ce qui retire les données directement identifiantes sans garantir une anonymisation irréversible ; les salons fermés sont purgés d'après leur date de création, faute de date de fermeture.
- Journaux : le gestionnaire d'erreurs général journalise le message brut des exceptions, à filtrer.
