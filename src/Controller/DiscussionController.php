<?php
declare(strict_types=1);

namespace Boogle\Controller;

use Boogle\Core\Database;
use Boogle\Core\Router;
use Boogle\Core\Session;
use Boogle\Core\View;
use Boogle\Repository\MessageRepository;
use Boogle\Repository\SalonRepository;
use Boogle\Service\DiscussionService;
use Boogle\Service\SalonException;
use PDOException;
use RuntimeException;
use Throwable;

final class DiscussionController
{
    public function fragment(): void
    {
        $joueur = Session::utilisateurId();
        session_write_close();
        header('Cache-Control: no-store');
        $id = $this->idSalon($_GET['id'] ?? null);
        try {
            $messages = $id === null || $joueur === null ? null : $this->service()->messages($joueur, $id);
            if ($messages === null) {
                header('Content-Type: text/plain; charset=utf-8');
                http_response_code(404);
                echo 'Ce salon n’existe plus.';
                return;
            }

            $html = View::fragment('salon_discussion', ['messages' => $messages]);
            header('Content-Type: text/html; charset=utf-8');
            http_response_code(200);
            echo $html;
        } catch (Throwable $erreur) {
            $this->journaliser($erreur);
            header('Content-Type: text/plain; charset=utf-8');
            http_response_code(500);
            echo 'Discussion indisponible.';
        }
    }

    public function envoyer(): void
    {
        $id = $this->idSalon($_POST['id'] ?? null);
        if ($id === null) {
            Session::ajouterMessage('erreur', 'Ce salon n’existe pas.');
            Router::rediriger('salons');
        }

        $message = $_POST['message'] ?? '';
        try {
            $joueur = Session::utilisateurId() ?? throw new RuntimeException('Session absente.');
            $this->service()->envoyer($joueur, $id, is_string($message) ? $message : '');
        } catch (SalonException $erreur) {
            Session::ajouterMessage('erreur', $erreur->getMessage());
        } catch (Throwable $erreur) {
            $this->journaliser($erreur);
            Session::ajouterMessage('erreur', 'La discussion est momentanément indisponible. Réessayez dans quelques instants.');
        }
        Router::rediriger('salon', ['id' => $id]);
    }

    private function idSalon(mixed $valeur): ?int
    {
        $id = filter_var($valeur, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
        return $id === false ? null : $id;
    }

    private function service(): DiscussionService
    {
        $pdo = Database::connexion();
        return new DiscussionService($pdo, new SalonRepository($pdo), new MessageRepository($pdo));
    }

    private function journaliser(Throwable $erreur): void
    {
        $detail = $erreur instanceof PDOException ? ' : Erreur PostgreSQL (code ' . $erreur->getCode() . ').' : '';
        error_log(get_class($erreur) . $detail);
    }
}
