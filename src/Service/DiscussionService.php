<?php
declare(strict_types=1);

namespace Boogle\Service;

use Boogle\Repository\MessageRepository;
use Boogle\Repository\SalonRepository;
use DateTimeImmutable;
use DateTimeZone;
use PDO;
use Throwable;

final class DiscussionService
{
    private const LONGUEUR_MAX = 300;
    private const FENETRE_SECONDES = 10;
    private const ENVOIS_MAX = 5;
    private const LIMITE = 50;
    private const MOTIF = '/^[^\p{Cc}\p{Cf}]{1,' . self::LONGUEUR_MAX . '}$/uD';

    public function __construct(
        private readonly PDO $pdo,
        private readonly SalonRepository $salons,
        private readonly MessageRepository $messages
    ) {
    }

    public function envoyer(int $idUtilisateur, int $idSalon, string $texte): void
    {
        $contenu = trim(preg_replace('/\s+/u', ' ', $texte) ?? '');
        if (preg_match(self::MOTIF, $contenu) !== 1) {
            throw new SalonException('Le message doit contenir de 1 à 300 caractères, sans caractère de contrôle.');
        }

        $this->transaction(function () use ($idUtilisateur, $idSalon, $contenu): void {
            $salon = $this->salons->verrouiller($idSalon);
            if ($salon === null || $salon['statut'] === 'ferme') {
                throw new SalonException('Ce salon n’existe plus.');
            }
            if ($this->salons->salonDuJoueur($idUtilisateur) !== $idSalon) {
                throw new SalonException('Vous n’êtes pas dans ce salon.');
            }
            if ($this->messages->compterRecents($idUtilisateur, self::FENETRE_SECONDES) >= self::ENVOIS_MAX) {
                throw new SalonException('Vous écrivez trop vite. Patientez quelques secondes.');
            }

            $this->messages->ajouter($idSalon, $idUtilisateur, $contenu);
            $this->salons->actualiserPresence($idSalon, $idUtilisateur);
        });
    }

    public function messages(int $idUtilisateur, int $idSalon): ?array
    {
        $salon = $this->salons->trouver($idSalon);
        if ($salon === null || $salon['statut'] === 'ferme' || $this->salons->salonDuJoueur($idUtilisateur) !== $idSalon) {
            return null;
        }

        $utc = new DateTimeZone('UTC');
        $paris = new DateTimeZone(ReglesJeu::FUSEAU_AFFICHAGE);
        $fil = [];
        foreach ($this->messages->recents($idSalon, self::LIMITE) as $ligne) {
            $date = new DateTimeImmutable($ligne['date_envoi'], $utc);
            $fil[] = [
                'pseudo' => $ligne['pseudo'],
                'texte' => $ligne['contenu'],
                'heure' => $date->setTimezone($paris)->format('H:i'),
                'moi' => (int) $ligne['utilisateur_id'] === $idUtilisateur,
            ];
        }

        return $fil;
    }

    private function transaction(callable $action): void
    {
        $this->pdo->beginTransaction();
        try {
            $action();
            $this->pdo->commit();
        } catch (Throwable $erreur) {
            $this->pdo->rollBack();
            throw $erreur;
        }
    }
}
