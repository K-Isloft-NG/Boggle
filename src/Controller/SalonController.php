<?php
declare(strict_types=1);

namespace Boogle\Controller;

use Boogle\Core\Csrf;
use Boogle\Core\Database;
use Boogle\Core\Router;
use Boogle\Core\Session;
use Boogle\Core\View;
use Boogle\Repository\SalonRepository;
use Boogle\Service\SalonException;
use Boogle\Service\SalonService;
use PDOException;
use RuntimeException;
use Throwable;

final class SalonController
{
    private const ABSENT = 'Ce salon n’existe plus.';
    private const INDISPONIBLE = 'Les salons sont momentanément indisponibles. Réessayez dans quelques instants.';

    public function liste(): void
    {
        try {
            $donnees = $this->service()->lister($this->identifiant());
            View::rendre('salons', ['titre' => 'Salons'] + $donnees);
        } catch (Throwable $erreur) {
            $this->pageIndisponible($erreur);
        }
    }

    public function afficher(): void
    {
        $id = $this->idSalon($_GET['id'] ?? null);
        if ($id === null) {
            View::rendre('erreur', ['titre' => 'Salon introuvable', 'message' => 'Ce salon n’existe pas.'], 404);
            return;
        }
        try {
            $detail = $this->service()->detail($this->identifiant(), $id);
            if ($detail === null) {
                Session::ajouterMessage('info', self::ABSENT);
                Router::rediriger('salons');
            }
            View::rendre('salon', ['titre' => $detail['salon']['nom']] + $detail);
        } catch (Throwable $erreur) {
            $this->pageIndisponible($erreur);
        }
    }

    public function creer(): void
    {
        $nom = $_POST['nom'] ?? '';
        $this->modifier(function (SalonService $service, int $joueur) use ($nom): void {
            $id = $service->creer($joueur, is_string($nom) ? $nom : '');
            Router::rediriger('salon', ['id' => $id]);
        });
    }

    public function rejoindre(): void
    {
        $id = $this->idPost();
        $this->modifier(function (SalonService $service, int $joueur) use ($id): void {
            $service->rejoindre($joueur, $id);
            Router::rediriger('salon', ['id' => $id]);
        });
    }

    public function quitter(): void
    {
        $id = $this->idPost();
        $this->modifier(function (SalonService $service, int $joueur) use ($id): void {
            $service->quitter($joueur, $id);
            Session::ajouterMessage('info', 'Vous avez quitté le salon.');
        });
    }

    public function fragmentListe(): void
    {
        $joueur = Session::utilisateurId();
        Csrf::jeton();
        session_write_close();
        header('Cache-Control: no-store');
        try {
            $donnees = $this->service()->lister($joueur ?? throw new RuntimeException('Session absente.'));
            $html = View::fragment('salons_liste', [
                'salons' => $donnees['salons'], 'monSalonId' => $donnees['monSalon']['id'] ?? null,
            ]);
            header('Content-Type: text/html; charset=utf-8');
            http_response_code(200);
            echo $html;
        } catch (Throwable $erreur) {
            $this->fragmentIndisponible($erreur);
        }
    }

    public function fragmentSalon(): void
    {
        $joueur = Session::utilisateurId();
        Csrf::jeton();
        session_write_close();
        header('Cache-Control: no-store');
        $id = $this->idSalon($_GET['id'] ?? null);
        try {
            $detail = $id === null ? null : $this->service()->detail(
                $joueur ?? throw new RuntimeException('Session absente.'), $id
            );
            if ($detail === null) {
                header('Content-Type: text/plain; charset=utf-8');
                http_response_code(404);
                echo self::ABSENT;
                return;
            }
            $html = View::fragment('salon_membres', $detail);
            header('Content-Type: text/html; charset=utf-8');
            http_response_code(200);
            echo $html;
        } catch (Throwable $erreur) {
            $this->fragmentIndisponible($erreur);
        }
    }

    private function idSalon(mixed $valeur): ?int
    {
        $id = filter_var($valeur, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
        return $id === false ? null : $id;
    }

    private function idPost(): int
    {
        $id = $this->idSalon($_POST['id'] ?? null);
        if ($id === null) {
            Session::ajouterMessage('erreur', 'Ce salon n’existe pas.');
            Router::rediriger('salons');
        }
        return $id;
    }

    private function identifiant(): int
    {
        return Session::utilisateurId() ?? throw new RuntimeException('Session absente.');
    }

    private function service(): SalonService
    {
        $pdo = Database::connexion();
        return new SalonService($pdo, new SalonRepository($pdo));
    }

    private function modifier(callable $action): never
    {
        try {
            $action($this->service(), $this->identifiant());
        } catch (SalonException $erreur) {
            Session::ajouterMessage('erreur', $erreur->getMessage());
        } catch (Throwable $erreur) {
            $this->journaliser($erreur);
            Session::ajouterMessage('erreur', self::INDISPONIBLE);
        }
        Router::rediriger('salons');
    }

    private function pageIndisponible(Throwable $erreur): void
    {
        $this->journaliser($erreur);
        View::rendre('erreur', ['titre' => 'Salons indisponibles', 'message' => self::INDISPONIBLE], 500);
    }

    private function fragmentIndisponible(Throwable $erreur): void
    {
        $this->journaliser($erreur);
        header('Content-Type: text/plain; charset=utf-8');
        http_response_code(500);
        echo 'Salons indisponibles.';
    }

    private function journaliser(Throwable $erreur): void
    {
        $detail = $erreur instanceof PDOException ? ' : Erreur PostgreSQL (code ' . $erreur->getCode() . ').' : '';
        error_log(get_class($erreur) . $detail);
    }
}
