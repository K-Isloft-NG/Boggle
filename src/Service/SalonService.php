<?php
declare(strict_types=1);

namespace Boogle\Service;

use Boogle\Repository\SalonRepository;
use PDO;
use PDOException;
use Throwable;

final class SalonService
{
    private const CAPACITE = 4;
    private const PRESENCE_SECONDES = 60;
    private const CONSERVATION_JOURS = 30;
    private const LIMITE = 50;
    private const MOTIF_NOM = "/^[\p{L}\p{N} '’_-]{3,30}$/uD";
    private const DEJA_MEMBRE = 'Vous êtes déjà dans un salon. Quittez-le avant d’en créer ou d’en rejoindre un autre.';
    private const SALON_ABSENT = 'Ce salon n’existe plus.';

    public function __construct(private readonly PDO $pdo, private readonly SalonRepository $depot)
    {
    }

    public function nettoyer(): void
    {
        $this->transaction(function (): void {
            $this->depot->supprimerInactifs(self::PRESENCE_SECONDES);
            $this->depot->fermerSalonsVides();
            $this->depot->supprimerSalonsFermes(self::CONSERVATION_JOURS);
            $this->depot->transfererCreateursAbsents();
        });
    }

    public function lister(int $idUtilisateur): array
    {
        $id = $this->depot->salonDuJoueur($idUtilisateur);
        if ($id !== null) {
            $this->depot->actualiserPresence($id, $idUtilisateur);
        }
        $this->nettoyer();
        $salons = $this->depot->salonsOuverts(self::LIMITE);
        $id = $this->depot->salonDuJoueur($idUtilisateur);
        $salon = $id === null ? null : $this->depot->trouver($id);
        $monSalon = $salon === null || $salon['statut'] === 'ferme' ? null : ['id' => $id, 'nom' => $salon['nom']];
        return ['salons' => $salons, 'monSalon' => $monSalon];
    }

    public function creer(int $idUtilisateur, string $nom): int
    {
        $nom = trim(preg_replace('/\s+/u', ' ', $nom) ?? '');
        if (preg_match(self::MOTIF_NOM, $nom) !== 1) {
            throw new SalonException('Le nom du salon doit contenir de 3 à 30 caractères : lettres, chiffres, espaces, tirets et apostrophes.');
        }
        $this->nettoyer();
        return $this->transaction(function () use ($idUtilisateur, $nom): int {
            if ($this->depot->salonDuJoueur($idUtilisateur) !== null) {
                throw new SalonException(self::DEJA_MEMBRE);
            }
            $idSalon = $this->depot->creer($nom, $idUtilisateur, self::CAPACITE);
            $this->ajouterMembre($idSalon, $idUtilisateur);
            return $idSalon;
        });
    }

    public function rejoindre(int $idUtilisateur, int $idSalon): void
    {
        $this->nettoyer();
        $this->transaction(function () use ($idUtilisateur, $idSalon): void {
            $salon = $this->verrouiller($idSalon);
            $salonActuel = $this->depot->salonDuJoueur($idUtilisateur);
            if ($salonActuel === $idSalon) {
                return;
            }
            if ($salonActuel !== null) {
                throw new SalonException(self::DEJA_MEMBRE);
            }
            if ($salon['statut'] === 'lance') {
                throw new SalonException('La partie de ce salon a déjà commencé.');
            }
            if ($this->depot->compterMembres($idSalon) >= $salon['capacite_max']) {
                throw new SalonException('Ce salon est complet.');
            }
            $this->ajouterMembre($idSalon, $idUtilisateur);
        });
    }

    public function quitter(int $idUtilisateur, int $idSalon): void
    {
        $this->transaction(function () use ($idUtilisateur, $idSalon): void {
            $salon = $this->verrouiller($idSalon);
            if ($salon['statut'] !== 'ouvert') {
                throw new SalonException('La partie a commencé : vous ne pouvez plus quitter ce salon.');
            }
            if (!$this->depot->retirerMembre($idSalon, $idUtilisateur)) {
                throw new SalonException('Vous n’êtes pas dans ce salon.');
            }
            if ($this->depot->compterMembres($idSalon) === 0) {
                $this->depot->fermer($idSalon);
            } elseif ((int) $salon['createur_id'] === $idUtilisateur) {
                $premier = $this->depot->premierMembre($idSalon);
                if ($premier !== null) {
                    $this->depot->definirCreateur($idSalon, $premier);
                }
            }
        });
    }

    public function detail(int $idUtilisateur, int $idSalon): ?array
    {
        if ($this->depot->salonDuJoueur($idUtilisateur) === $idSalon) {
            $this->depot->actualiserPresence($idSalon, $idUtilisateur);
        }
        $this->nettoyer();
        $ligne = $this->depot->trouver($idSalon);
        if ($ligne === null || $ligne['statut'] === 'ferme') {
            return null;
        }

        $createur = (int) $ligne['createur_id'];
        $membres = [];
        $estMembre = false;
        foreach ($this->depot->membres($idSalon) as $membre) {
            $id = (int) $membre['utilisateur_id'];
            $moi = $id === $idUtilisateur;
            $estMembre = $estMembre || $moi;
            $membres[] = ['pseudo' => $membre['pseudo'], 'createur' => $id === $createur, 'moi' => $moi];
        }
        $salonActuel = $this->depot->salonDuJoueur($idUtilisateur);
        $complet = count($membres) >= $ligne['capacite_max'];

        return [
            'salon' => [
                'id' => (int) $ligne['id'], 'nom' => $ligne['nom'], 'createur_pseudo' => $ligne['createur_pseudo'],
                'capacite_max' => (int) $ligne['capacite_max'], 'statut' => $ligne['statut'],
            ],
            'membres' => $membres,
            'estMembre' => $estMembre,
            'estCreateur' => $estMembre && $createur === $idUtilisateur,
            'complet' => $complet,
            'peutRejoindre' => $ligne['statut'] === 'ouvert' && !$complet && !$estMembre && $salonActuel === null,
            'dansUnAutreSalon' => $salonActuel !== null && $salonActuel !== $idSalon,
        ];
    }

    private function verrouiller(int $idSalon): array
    {
        $salon = $this->depot->verrouiller($idSalon);
        if ($salon === null || $salon['statut'] === 'ferme') {
            throw new SalonException(self::SALON_ABSENT);
        }
        return $salon;
    }

    private function ajouterMembre(int $idSalon, int $idUtilisateur): void
    {
        try {
            $this->depot->ajouterMembre($idSalon, $idUtilisateur);
        } catch (PDOException $erreur) {
            if ((string) $erreur->getCode() === '23505') {
                throw new SalonException(self::DEJA_MEMBRE, 0, $erreur);
            }
            throw $erreur;
        }
    }

    private function transaction(callable $action): mixed
    {
        $this->pdo->beginTransaction();
        try {
            $resultat = $action();
            $this->pdo->commit();
            return $resultat;
        } catch (Throwable $erreur) {
            $this->pdo->rollBack();
            throw $erreur;
        }
    }
}
