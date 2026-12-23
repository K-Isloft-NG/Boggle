<?php
declare(strict_types=1);

namespace Boogle\Repository;

use PDO;
use PDOStatement;

final class MessageRepository
{
    public function __construct(private readonly PDO $pdo)
    {
    }

    public function ajouter(int $salonId, int $utilisateurId, string $contenu): void
    {
        $this->preparer(
            'INSERT INTO php_salon_messages (salon_id, utilisateur_id, contenu) VALUES (:salon, :joueur, :contenu)',
            ['salon' => $salonId, 'joueur' => $utilisateurId, 'contenu' => $contenu]
        );
    }

    public function supprimerPourUtilisateur(int $utilisateurId): void
    {
        $this->preparer('DELETE FROM php_salon_messages WHERE utilisateur_id = :joueur', ['joueur' => $utilisateurId]);
    }

    public function duJoueur(int $utilisateurId): array
    {
        $requete = $this->preparer(
            'SELECT m.salon_id, s.nom AS salon, m.contenu, m.date_envoi
             FROM php_salon_messages m JOIN php_salons s ON s.id = m.salon_id
             WHERE m.utilisateur_id = :joueur ORDER BY m.id',
            ['joueur' => $utilisateurId]
        );
        return $requete->fetchAll(PDO::FETCH_ASSOC);
    }

    public function recents(int $salonId, int $limite): array
    {
        $requete = $this->preparer(
            'SELECT m.id, m.utilisateur_id, u.pseudo, m.contenu, m.date_envoi
             FROM (SELECT id, utilisateur_id, contenu, date_envoi
                   FROM php_salon_messages WHERE salon_id = :salon ORDER BY id DESC LIMIT :limite) m
             JOIN php_utilisateurs u ON u.id = m.utilisateur_id
             ORDER BY m.id ASC',
            ['salon' => $salonId, 'limite' => $limite]
        );

        return $requete->fetchAll(PDO::FETCH_ASSOC);
    }

    public function compterRecents(int $utilisateurId, int $secondes): int
    {
        $requete = $this->preparer(
            'SELECT COUNT(*) FROM php_salon_messages
             WHERE utilisateur_id = :joueur
             AND date_envoi > (NOW() AT TIME ZONE \'UTC\') - CAST(:secondes AS integer) * INTERVAL \'1 second\'',
            ['joueur' => $utilisateurId, 'secondes' => $secondes]
        );

        return (int) $requete->fetchColumn();
    }

    private function preparer(string $sql, array $valeurs): PDOStatement
    {
        $requete = $this->pdo->prepare($sql);
        foreach ($valeurs as $nom => $valeur) {
            $requete->bindValue(':' . $nom, $valeur, is_int($valeur) ? PDO::PARAM_INT : PDO::PARAM_STR);
        }
        $requete->execute();

        return $requete;
    }
}
