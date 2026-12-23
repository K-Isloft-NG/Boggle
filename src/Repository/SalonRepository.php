<?php
declare(strict_types=1);

namespace Boogle\Repository;

use PDO;
use PDOStatement;

final class SalonRepository
{
    public function __construct(private readonly PDO $pdo)
    {
    }

    public function creer(string $nom, int $createurId, int $capacite): int
    {
        $requete = $this->preparer(
            'INSERT INTO php_salons (nom, createur_id, capacite_max) VALUES (:nom, :createur, :capacite) RETURNING id',
            ['nom' => $nom, 'createur' => $createurId, 'capacite' => $capacite]
        );
        return (int) $requete->fetchColumn();
    }

    public function verrouiller(int $salonId): ?array
    {
        $requete = $this->preparer(
            'SELECT id, nom, createur_id, statut, capacite_max FROM php_salons WHERE id = :salon FOR UPDATE',
            ['salon' => $salonId]
        );
        $ligne = $requete->fetch(PDO::FETCH_ASSOC);
        return $ligne === false ? null : $ligne;
    }

    public function trouver(int $salonId): ?array
    {
        $requete = $this->preparer(
            'SELECT s.id, s.nom, s.createur_id, s.statut, s.capacite_max, u.pseudo AS createur_pseudo
             FROM php_salons s JOIN php_utilisateurs u ON u.id = s.createur_id WHERE s.id = :salon',
            ['salon' => $salonId]
        );
        $ligne = $requete->fetch(PDO::FETCH_ASSOC);
        return $ligne === false ? null : $ligne;
    }

    public function salonDuJoueur(int $utilisateurId): ?int
    {
        $requete = $this->preparer(
            'SELECT salon_id FROM php_salon_membres WHERE utilisateur_id = :joueur',
            ['joueur' => $utilisateurId]
        );
        $id = $requete->fetchColumn();
        return $id === false ? null : (int) $id;
    }

    public function compterMembres(int $salonId): int
    {
        $requete = $this->preparer(
            'SELECT COUNT(*) FROM php_salon_membres WHERE salon_id = :salon',
            ['salon' => $salonId]
        );
        return (int) $requete->fetchColumn();
    }

    public function membres(int $salonId): array
    {
        $requete = $this->preparer(
            'SELECT m.utilisateur_id, u.pseudo FROM php_salon_membres m
             JOIN php_utilisateurs u ON u.id = m.utilisateur_id
             WHERE m.salon_id = :salon ORDER BY m.date_arrivee, m.utilisateur_id',
            ['salon' => $salonId]
        );
        return $requete->fetchAll(PDO::FETCH_ASSOC);
    }

    public function salonsOuverts(int $limite): array
    {
        $requete = $this->preparer(
            'SELECT s.id, s.nom, u.pseudo AS createur_pseudo, s.capacite_max,
                    (SELECT COUNT(*) FROM php_salon_membres m WHERE m.salon_id = s.id) AS nb_membres
             FROM php_salons s JOIN php_utilisateurs u ON u.id = s.createur_id
             WHERE s.statut = \'ouvert\' ORDER BY s.date_creation DESC, s.id DESC LIMIT :limite',
            ['limite' => $limite]
        );
        return $requete->fetchAll(PDO::FETCH_ASSOC);
    }

    public function ajouterMembre(int $salonId, int $utilisateurId): void
    {
        $this->preparer(
            'INSERT INTO php_salon_membres (salon_id, utilisateur_id) VALUES (:salon, :joueur)',
            ['salon' => $salonId, 'joueur' => $utilisateurId]
        );
    }

    public function retirerDeTousLesSalons(int $utilisateurId): void
    {
        $this->preparer('DELETE FROM php_salon_membres WHERE utilisateur_id = :joueur', ['joueur' => $utilisateurId]);
    }

    // Les membres et les messages sont supprimés avec le salon grâce à ON DELETE CASCADE.
    public function supprimerSalonsFermes(int $jours): int
    {
        $requete = $this->preparer(
            'DELETE FROM php_salons WHERE statut = \'ferme\' AND date_creation < NOW() - CAST(:jours AS integer) * INTERVAL \'1 day\'',
            ['jours' => $jours]
        );
        return $requete->rowCount();
    }

    public function retirerMembre(int $salonId, int $utilisateurId): bool
    {
        $requete = $this->preparer(
            'DELETE FROM php_salon_membres WHERE salon_id = :salon AND utilisateur_id = :joueur',
            ['salon' => $salonId, 'joueur' => $utilisateurId]
        );
        return $requete->rowCount() > 0;
    }

    public function premierMembre(int $salonId): ?int
    {
        $requete = $this->preparer(
            'SELECT utilisateur_id FROM php_salon_membres WHERE salon_id = :salon ORDER BY date_arrivee, utilisateur_id LIMIT 1',
            ['salon' => $salonId]
        );
        $id = $requete->fetchColumn();
        return $id === false ? null : (int) $id;
    }

    public function definirCreateur(int $salonId, int $utilisateurId): void
    {
        $this->preparer(
            'UPDATE php_salons SET createur_id = :joueur WHERE id = :salon',
            ['joueur' => $utilisateurId, 'salon' => $salonId]
        );
    }

    public function fermer(int $salonId): void
    {
        $this->preparer(
            'UPDATE php_salons SET statut = \'ferme\' WHERE id = :salon',
            ['salon' => $salonId]
        );
    }

    public function actualiserPresence(int $salonId, int $utilisateurId): void
    {
        $this->preparer(
            'UPDATE php_salon_membres SET derniere_activite = NOW() WHERE salon_id = :salon AND utilisateur_id = :joueur',
            ['salon' => $salonId, 'joueur' => $utilisateurId]
        );
    }

    // Prend les mêmes verrous que les opérations de rejoindre et de quitter.
    public function supprimerInactifs(int $secondes): int
    {
        $requete = $this->preparer(
            'WITH seuil AS (SELECT NOW() - CAST(:secondes AS integer) * INTERVAL \'1 second\' AS instant),
             salons_inactifs AS MATERIALIZED (
                 SELECT s.id FROM php_salons s
                 WHERE EXISTS (SELECT 1 FROM php_salon_membres m, seuil
                               WHERE m.salon_id = s.id AND m.derniere_activite < seuil.instant)
                 ORDER BY s.id FOR UPDATE
             )
             DELETE FROM php_salon_membres m USING salons_inactifs s, seuil
             WHERE m.salon_id = s.id AND m.derniere_activite < seuil.instant',
            ['secondes' => $secondes]
        );
        return $requete->rowCount();
    }

    public function fermerSalonsVides(): int
    {
        $requete = $this->preparer(
            'UPDATE php_salons s SET statut = \'ferme\' WHERE s.statut = \'ouvert\'
             AND NOT EXISTS (SELECT 1 FROM php_salon_membres m WHERE m.salon_id = s.id)'
        );
        return $requete->rowCount();
    }

    public function transfererCreateursAbsents(): int
    {
        $requete = $this->preparer(
            'UPDATE php_salons s SET createur_id = premier.utilisateur_id
             FROM (SELECT DISTINCT ON (salon_id) salon_id, utilisateur_id FROM php_salon_membres
                   ORDER BY salon_id, date_arrivee, utilisateur_id) premier
             WHERE s.id = premier.salon_id AND s.statut = \'ouvert\'
             AND NOT EXISTS (SELECT 1 FROM php_salon_membres m WHERE m.salon_id = s.id AND m.utilisateur_id = s.createur_id)'
        );
        return $requete->rowCount();
    }

    private function preparer(string $sql, array $valeurs = []): PDOStatement
    {
        $requete = $this->pdo->prepare($sql);
        foreach ($valeurs as $nom => $valeur) {
            $requete->bindValue(':' . $nom, $valeur, is_int($valeur) ? PDO::PARAM_INT : PDO::PARAM_STR);
        }
        $requete->execute();
        return $requete;
    }
}
