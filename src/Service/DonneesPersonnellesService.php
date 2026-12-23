<?php
declare(strict_types=1);

namespace Boogle\Service;

use Boogle\Repository\MessageRepository;
use Boogle\Repository\ReinitialisationRepository;
use Boogle\Repository\SalonRepository;
use Boogle\Repository\UtilisateurRepository;
use DateTimeImmutable;
use PDO;
use RuntimeException;
use Throwable;

/** Droits d'accès, de portabilité et d'effacement d'un joueur. */
final class DonneesPersonnellesService
{
    public function __construct(
        private readonly PDO $pdo,
        private readonly UtilisateurRepository $utilisateurs,
        private readonly MessageRepository $messages,
        private readonly SalonRepository $salons,
        private readonly ReinitialisationRepository $jetons,
        private readonly HistoriqueService $historique,
        private readonly AuthService $auth
    ) {
    }

    public function exporter(int $id): array
    {
        $profil = $this->utilisateurs->profilParId($id);
        if ($profil === null) {
            throw new RuntimeException('Compte introuvable.');
        }
        $parties = array_map(static function (array $partie): array {
            unset($partie['id']);
            return $partie;
        }, $this->historique->partiesDuJoueur($id));
        $messages = array_map(static fn (array $message): array => [
            'salon' => $message['salon'],
            'contenu' => $message['contenu'],
            'date_envoi_utc' => $message['date_envoi'],
        ], $this->messages->duJoueur($id));

        return [
            'compte' => [
                'pseudo' => $profil['pseudo'],
                'email' => $profil['email'],
                'date_inscription' => (new DateTimeImmutable($profil['date_creation']))->format('Y-m-d'),
            ],
            'parties' => $parties,
            'messages' => $messages,
        ];
    }

    public function supprimer(int $id, string $motDePasse, string $adresseIp): array
    {
        $profil = $this->utilisateurs->profilParId($id);
        if ($profil === null) {
            throw new RuntimeException('Compte introuvable.');
        }
        if ($this->auth->connecter($profil['email'], $motDePasse, $adresseIp) === null) {
            return ['suppression' => 'Le mot de passe est incorrect.'];
        }

        $this->pdo->beginTransaction();
        try {
            $this->salons->retirerDeTousLesSalons($id);
            $this->messages->supprimerPourUtilisateur($id);
            $this->jetons->supprimerPourUtilisateur($id);
            $this->utilisateurs->anonymiser($id, password_hash(bin2hex(random_bytes(32)), PASSWORD_DEFAULT));
            $this->pdo->commit();
        } catch (Throwable $erreur) {
            $this->pdo->rollBack();
            throw $erreur;
        }
        return [];
    }
}
