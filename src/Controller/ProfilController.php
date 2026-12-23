<?php
declare(strict_types=1);

namespace Boogle\Controller;

use Boogle\Core\Database;
use Boogle\Core\Requete;
use Boogle\Core\Router;
use Boogle\Core\Session;
use Boogle\Core\View;
use Boogle\Repository\MessageRepository;
use Boogle\Repository\PartieRepository;
use Boogle\Repository\ReinitialisationRepository;
use Boogle\Repository\SalonRepository;
use Boogle\Repository\TentativeConnexionRepository;
use Boogle\Repository\UtilisateurRepository;
use Boogle\Service\AuthService;
use Boogle\Service\ConnexionVerrouilleeException;
use Boogle\Service\DonneesPersonnellesService;
use Boogle\Service\HistoriqueService;
use Boogle\Service\ProfilService;
use Throwable;

final class ProfilController
{
    public function afficher(): void
    {
        try {
            $profil = $this->service()->consulter($this->identifiant());
            if ($profil === null) {
                $this->sessionTerminee();
            }
            $this->rendreProfil($profil);
        } catch (Throwable $erreur) {
            $this->rendreErreur($erreur, 'Votre profil est momentanément indisponible. Réessayez dans quelques instants.');
        }
    }

    public function changerMotDePasse(): void
    {
        try {
            $id = $this->identifiant();
            $service = $this->service();
            $profil = $service->consulter($id);
            if ($profil === null) {
                $this->sessionTerminee();
            }
            try {
                $erreurs = $service->changerMotDePasse(
                    $id, $this->champ('mot_de_passe_actuel'), $this->champ('mot_de_passe'),
                    $this->champ('confirmation'), Requete::adresseIp()
                );
            } catch (ConnexionVerrouilleeException) {
                $this->rendreProfil($profil, [], 'Trop de tentatives échouées. Réessayez dans quelques minutes.', 429);
                return;
            }
            if ($erreurs !== []) {
                $this->rendreProfil($profil, $erreurs, null, 422);
                return;
            }
            Session::connecter($id, $profil['pseudo']);
            Session::ajouterMessage('succes', 'Votre mot de passe a été modifié.');
            Router::rediriger('profil');
        } catch (Throwable $erreur) {
            $this->rendreErreur($erreur, 'Le mot de passe n’a pas pu être modifié pour le moment. Réessayez dans quelques instants.');
        }
    }

    public function exporter(): void
    {
        try {
            $donnees = $this->donneesPersonnelles()->exporter($this->identifiant());
            $json = json_encode($donnees, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR);
            header('Content-Type: application/json; charset=utf-8');
            header('Content-Disposition: attachment; filename="boggle-mes-donnees.json"');
            header('Cache-Control: no-store');
            echo $json;
        } catch (Throwable $erreur) {
            $this->rendreErreur($erreur, 'Vos données sont momentanément indisponibles. Réessayez dans quelques instants.');
        }
    }

    public function supprimerCompte(): void
    {
        try {
            $id = $this->identifiant();
            $profil = $this->service()->consulter($id);
            if ($profil === null) {
                $this->sessionTerminee();
            }
            if (($_POST['confirmer'] ?? null) !== '1') {
                $this->rendreProfil($profil, ['suppression' => 'Cochez la case pour confirmer la suppression définitive.'], null, 422);
                return;
            }
            try {
                $erreurs = $this->donneesPersonnelles()->supprimer($id, $this->champ('mot_de_passe_suppression'), Requete::adresseIp());
            } catch (ConnexionVerrouilleeException) {
                $this->rendreProfil($profil, [], 'Trop de tentatives échouées. Réessayez dans quelques minutes.', 429);
                return;
            }
            if ($erreurs !== []) {
                $this->rendreProfil($profil, $erreurs, null, 422);
                return;
            }
            Session::deconnecter();
            Session::demarrer();
            Session::ajouterMessage('succes', 'Votre compte a été supprimé. Vos données personnelles ont été effacées.');
            Router::rediriger('accueil');
        } catch (Throwable $erreur) {
            $this->rendreErreur($erreur, 'Vos données sont momentanément indisponibles. Réessayez dans quelques instants.');
        }
    }

    public function afficherPublic(): void
    {
        $pseudo = $_GET['pseudo'] ?? null;
        if (!is_string($pseudo) || preg_match('/^[\p{L}\p{N}_-]{3,30}$/u', $pseudo) !== 1) {
            $this->joueurIntrouvable();
            return;
        }
        try {
            $profil = $this->service()->profilPublic($pseudo);
            if ($profil === null) {
                $this->joueurIntrouvable();
                return;
            }
            View::rendre('joueur', ['titre' => $profil['pseudo'], 'profil' => $profil]);
        } catch (Throwable $erreur) {
            $this->rendreErreur($erreur, 'Votre profil est momentanément indisponible. Réessayez dans quelques instants.');
        }
    }

    private function service(): ProfilService
    {
        $pdo = Database::connexion();
        $utilisateurs = new UtilisateurRepository($pdo);

        return new ProfilService($pdo, $utilisateurs, new ReinitialisationRepository($pdo),
            new AuthService($utilisateurs, new TentativeConnexionRepository($pdo)));
    }

    private function donneesPersonnelles(): DonneesPersonnellesService
    {
        $pdo = Database::connexion();
        $utilisateurs = new UtilisateurRepository($pdo);
        return new DonneesPersonnellesService(
            $pdo, $utilisateurs, new MessageRepository($pdo), new SalonRepository($pdo),
            new ReinitialisationRepository($pdo), new HistoriqueService(new PartieRepository($pdo)),
            new AuthService($utilisateurs, new TentativeConnexionRepository($pdo))
        );
    }

    private function identifiant(): int
    {
        $id = Session::utilisateurId();
        if ($id === null) {
            $this->sessionTerminee();
        }
        return $id;
    }

    private function sessionTerminee(): never
    {
        Session::deconnecter();
        Session::demarrer();
        Session::ajouterMessage('info', 'Votre session a pris fin.');
        Router::rediriger('accueil');
    }

    private function champ(string $nom): string
    {
        $valeur = $_POST[$nom] ?? '';
        return is_string($valeur) ? $valeur : '';
    }

    private function rendreProfil(array $profil, array $erreurs = [], ?string $erreurGenerale = null, int $statut = 200): void
    {
        View::rendre('profil', ['titre' => 'Mon profil', 'profil' => $profil, 'erreurs' => $erreurs,
            'erreurGenerale' => $erreurGenerale], $statut);
    }

    private function joueurIntrouvable(): void
    {
        View::rendre('erreur', ['titre' => 'Joueur introuvable', 'message' => 'Ce joueur n’existe pas.'], 404);
    }

    private function rendreErreur(Throwable $erreur, string $message): void
    {
        error_log(get_class($erreur));
        View::rendre('erreur', ['titre' => 'Erreur', 'message' => $message], 500);
    }
}
