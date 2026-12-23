<?php
declare(strict_types=1);

require __DIR__ . '/../src/bootstrap.php';

use Boogle\Controller\AccueilController;
use Boogle\Controller\AuthController;
use Boogle\Controller\DiscussionController;
use Boogle\Controller\InformationController;
use Boogle\Controller\MotDePasseController;
use Boogle\Controller\PartieController;
use Boogle\Controller\ProfilController;
use Boogle\Controller\PreparationController;
use Boogle\Controller\ReglesController;
use Boogle\Controller\SalonController;
use Boogle\Core\Router;
use Boogle\Core\Database;
use Boogle\Repository\UtilisateurRepository;

// Liste blanche des pages : toute valeur de ?page= absente de ce tableau renvoie une erreur 404.
$routeur = new Router([
    'accueil' => [
        'controleur' => AccueilController::class,
        'actions'    => ['GET' => 'afficher'],
        'prive'      => false,
    ],
    'comment-jouer' => [
        'controleur' => ReglesController::class,
        'actions'    => ['GET' => 'afficher'],
        'prive'      => false,
    ],
    'confidentialite' => [
        'controleur' => InformationController::class,
        'actions'    => ['GET' => 'confidentialite'],
        'prive'      => false,
    ],
    'mentions-legales' => [
        'controleur' => InformationController::class,
        'actions'    => ['GET' => 'mentionsLegales'],
        'prive'      => false,
    ],
    'connexion' => [
        'controleur' => AuthController::class,
        'actions'    => ['POST' => 'connexion'],
        'prive'      => false,
    ],
    'inscription' => [
        'controleur' => AuthController::class,
        'actions'    => ['GET' => 'formulaireInscription', 'POST' => 'inscription'],
        'prive'      => false,
    ],
    'mot-de-passe-oublie' => [
        'controleur' => MotDePasseController::class,
        'actions'    => ['GET' => 'formulaireOubli', 'POST' => 'demande'],
        'prive'      => false,
    ],
    'reinitialisation' => [
        'controleur' => MotDePasseController::class,
        'actions'    => ['GET' => 'formulaireReinitialisation', 'POST' => 'reinitialisation'],
        'prive'      => false,
    ],
    'deconnexion' => [
        'controleur' => AuthController::class,
        'actions'    => ['POST' => 'deconnexion'],
        'prive'      => true,
    ],
    'parties' => [
        'controleur' => PartieController::class,
        'actions'    => ['GET' => 'liste'],
        'prive'      => true,
    ],
    'grille-en-preparation' => [
        'controleur' => PreparationController::class,
        'actions'    => ['GET' => 'afficher'],
        'prive'      => true,
    ],
    'profil' => [
        'controleur' => ProfilController::class,
        'actions'    => ['GET' => 'afficher'],
        'prive'      => true,
    ],
    'profil-mot-de-passe' => [
        'controleur' => ProfilController::class,
        'actions'    => ['POST' => 'changerMotDePasse'],
        'prive'      => true,
    ],
    'profil-export' => [
        'controleur' => ProfilController::class,
        'actions'    => ['GET' => 'exporter'],
        'prive'      => true,
    ],
    'profil-supprimer' => [
        'controleur' => ProfilController::class,
        'actions'    => ['POST' => 'supprimerCompte'],
        'prive'      => true,
    ],
    'joueur' => [
        'controleur' => ProfilController::class,
        'actions'    => ['GET' => 'afficherPublic'],
        'prive'      => true,
    ],
    'nouvelle-partie' => [
        'jeu'        => true,
        'controleur' => PartieController::class,
        'actions'    => ['POST' => 'nouvelle'],
        'prive'      => true,
    ],
    'partie' => [
        'jeu'        => true,
        'controleur' => PartieController::class,
        'actions'    => ['GET' => 'afficher', 'POST' => 'proposer'],
        'prive'      => true,
    ],
    'terminer-partie' => [
        'jeu'        => true,
        'controleur' => PartieController::class,
        'actions'    => ['POST' => 'terminer'],
        'prive'      => true,
    ],
    'abandonner-partie' => [
        'jeu'        => true,
        'controleur' => PartieController::class,
        'actions'    => ['POST' => 'abandonner'],
        'prive'      => true,
    ],
    'salons' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['GET' => 'liste'],
        'prive'      => true,
    ],
    'salons-fragment' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['GET' => 'fragmentListe'],
        'prive'      => true,
    ],
    'salon-creer' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['POST' => 'creer'],
        'prive'      => true,
    ],
    'salon' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['GET' => 'afficher'],
        'prive'      => true,
    ],
    'salon-fragment' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['GET' => 'fragmentSalon'],
        'prive'      => true,
    ],
    'salon-rejoindre' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['POST' => 'rejoindre'],
        'prive'      => true,
    ],
    'salon-quitter' => [
        'jeu'        => true,
        'controleur' => SalonController::class,
        'actions'    => ['POST' => 'quitter'],
        'prive'      => true,
    ],
    'salon-messages' => [
        'jeu'        => true,
        'controleur' => DiscussionController::class,
        'actions'    => ['GET' => 'fragment'],
        'prive'      => true,
    ],
    'salon-message-envoyer' => [
        'jeu'        => true,
        'controleur' => DiscussionController::class,
        'actions'    => ['POST' => 'envoyer'],
        'prive'      => true,
    ],
], static fn (int $id): bool => (new UtilisateurRepository(Database::connexion()))->estActif($id));

$routeur->repartir();
