<?php
declare(strict_types=1);

namespace Boogle\Service;

use Boogle\Repository\ReinitialisationRepository;
use Boogle\Repository\UtilisateurRepository;
use DateTimeImmutable;
use PDO;
use RuntimeException;
use Throwable;

final class ProfilService
{
    public function __construct(
        private readonly PDO $pdo,
        private readonly UtilisateurRepository $utilisateurs,
        private readonly ReinitialisationRepository $jetons,
        private readonly AuthService $auth
    ) {
    }

    public function consulter(int $idUtilisateur): ?array
    {
        $profil = $this->utilisateurs->profilParId($idUtilisateur);
        if ($profil === null) {
            return null;
        }

        return [
            'pseudo' => $profil['pseudo'],
            'email' => $profil['email'],
            'inscription' => (new DateTimeImmutable($profil['date_creation']))->format('d/m/Y'),
        ];
    }

    public function profilPublic(string $pseudo): ?array
    {
        if (preg_match('/^[\p{L}\p{N}_-]{3,30}$/u', $pseudo) !== 1) {
            return null;
        }
        $profil = $this->utilisateurs->profilPublicParPseudo($pseudo);
        if ($profil === null) {
            return null;
        }

        return [
            'pseudo' => $profil['pseudo'],
            'inscription' => (new DateTimeImmutable($profil['date_creation']))->format('d/m/Y'),
        ];
    }

    public function changerMotDePasse(
        int $idUtilisateur, string $actuel, string $nouveau, string $confirmation, string $adresseIp
    ): array {
        $profil = $this->utilisateurs->profilParId($idUtilisateur);
        if ($profil === null) {
            throw new RuntimeException('Compte introuvable.');
        }
        $erreurs = AuthService::validerMotDePasse($nouveau, $confirmation);
        if ($erreurs !== []) {
            return $erreurs;
        }
        if ($nouveau === $actuel) {
            return ['mot_de_passe' => 'Le nouveau mot de passe doit être différent de l’ancien.'];
        }
        if ($this->auth->connecter($profil['email'], $actuel, $adresseIp) === null) {
            return ['actuel' => 'Le mot de passe actuel est incorrect.'];
        }

        $this->pdo->beginTransaction();
        try {
            $this->utilisateurs->changerMotDePasse($idUtilisateur, password_hash($nouveau, PASSWORD_DEFAULT));
            $this->jetons->supprimerPourUtilisateur($idUtilisateur);
            $this->pdo->commit();
        } catch (Throwable $erreur) {
            $this->pdo->rollBack();
            throw $erreur;
        }

        return [];
    }
}
