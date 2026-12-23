<?php
declare(strict_types=1);

namespace Boogle\Controller;

use Boogle\Core\Config;
use Boogle\Core\Database;
use Boogle\Core\Router;
use Boogle\Core\Session;
use Boogle\Core\View;
use Boogle\Repository\PartieRepository;
use Boogle\Service\EnregistrementPartieService;
use Boogle\Service\ExemplesParties;
use Boogle\Service\HistoriqueService;
use Boogle\Service\Moteur;
use Boogle\Service\MoteurException;
use Boogle\Service\PartieService;
use InvalidArgumentException;
use PDOException;
use Throwable;

/**
 * Partie solo en session et historique du joueur.
 */
final class PartieController
{
    private const MOTIFS = [
        'trop_court'         => 'trop court',
        'doublon'           => 'déjà proposé',
        'absent_grille'     => 'absent de la grille',
        'absent_dictionnaire' => 'absent du dictionnaire',
    ];

    private readonly PartieService $service;

    public function __construct()
    {
        $moteur = new Moteur(
            Config::obtenir('MOTEUR_BIN', '/opt/boogle/moteur/bin'),
            Config::obtenir('MOTEUR_DICO', '/opt/boogle/donnees/dico.lex'),
            Config::obtenir('MOTEUR_FREQUENCES', '/opt/boogle/donnees/chartable.txt')
        );
        $enregistrement = new EnregistrementPartieService(
            static fn (): PartieRepository => new PartieRepository(Database::connexion())
        );
        $this->service = new PartieService($moteur, $enregistrement);
    }

    public function liste(): void
    {
        if (!Config::jeuActif()) {
            View::rendre('parties', [
                'titre' => 'Vos parties',
                'parties' => ExemplesParties::liste(),
                'indisponible' => false,
                'exemples' => true,
            ]);
            return;
        }
        $idUtilisateur = Session::utilisateurId();
        $parties = [];
        $indisponible = false;
        if ($idUtilisateur === null) {
            error_log('Historique indisponible : identifiant utilisateur absent.');
            $indisponible = true;
        } else {
            try {
                $historique = new HistoriqueService(new PartieRepository(Database::connexion()));
                $parties = $historique->partiesDuJoueur($idUtilisateur);
            } catch (Throwable $erreur) {
                // Les détails PostgreSQL peuvent contenir des données de la requête.
                $message = $erreur instanceof PDOException
                    ? 'Erreur PostgreSQL (code ' . $erreur->getCode() . ').'
                    : 'Impossible de charger l’historique.';
                error_log(get_class($erreur) . ' : ' . $message);
                $indisponible = true;
            }
        }

        View::rendre('parties', [
            'titre'    => 'Vos parties',
            'parties'  => $parties,
            'indisponible' => $indisponible,
        ]);
    }

    public function nouvelle(): void
    {
        try {
            $this->service->demarrer();
        } catch (MoteurException $erreur) {
            $this->signalerErreurMoteur($erreur);
            Router::rediriger('parties');
        }

        Router::rediriger('partie');
    }

    public function afficher(): void
    {
        try {
            $partie = $this->service->partieEnCours();
        } catch (MoteurException $erreur) {
            $this->signalerErreurMoteur($erreur);
            Router::rediriger('partie');
        }

        if ($partie === null) {
            Session::ajouterMessage('info', 'Lancez une nouvelle partie pour jouer.');
            Router::rediriger('parties');
        }

        if ($partie['terminee']) {
            View::rendre('resultat', ['titre' => 'Partie terminée', 'partie' => $partie, 'motifs' => self::MOTIFS]);
            return;
        }

        View::rendre('partie', [
            'titre'   => 'Partie en cours',
            'partie'  => $partie,
            'motifs'  => self::MOTIFS,
            'secondesRestantes' => $this->service->secondesRestantes(),
        ]);
    }

    public function proposer(): void
    {
        $saisie = $_POST['mot'] ?? '';
        try {
            $proposition = $this->service->proposer(is_string($saisie) ? $saisie : '');
            $mot = $proposition['mot'];
            if ($proposition['valide']) {
                $points = $proposition['points'];
                $unite = $points === 1 ? 'point' : 'points';
                Session::ajouterMessage('succes', "$mot : $points $unite");
            } else {
                Session::ajouterMessage('erreur', $mot . ' : ' . self::MOTIFS[$proposition['motif_rejet']]);
            }
        } catch (InvalidArgumentException $erreur) {
            Session::ajouterMessage('erreur', $erreur->getMessage());
        } catch (MoteurException $erreur) {
            $this->signalerErreurMoteur($erreur);
        }

        Router::rediriger('partie');
    }

    public function terminer(): void
    {
        try {
            $this->service->terminer();
        } catch (MoteurException $erreur) {
            $this->signalerErreurMoteur($erreur);
        }

        Router::rediriger('partie');
    }

    public function abandonner(): void
    {
        $this->service->abandonner();
        $message = $this->service->abandonNonEnregistre()
            ? "Partie abandonnée, mais elle n’a pas pu être enregistrée."
            : 'Partie abandonnée.';
        Session::ajouterMessage('info', $message);
        Router::rediriger('parties');
    }

    private function signalerErreurMoteur(MoteurException $erreur): void
    {
        error_log($erreur->getMessage());
        Session::ajouterMessage('erreur', 'Le moteur de jeu est indisponible pour le moment.');
    }
}
