<?php
declare(strict_types=1);

namespace Boogle\Repository;

use Boogle\Model\Utilisateur;
use PDO;
use PDOException;

/** Accès à la table php_utilisateurs. Toutes les requêtes sont préparées. */
final class UtilisateurRepository
{
    public function __construct(private readonly PDO $pdo)
    {
    }

    /** Retourne le compte actif correspondant à cette adresse ; un compte désactivé est traité comme absent. */
    public function trouverParEmail(string $email): ?Utilisateur
    {
        $requete = $this->pdo->prepare(
            'SELECT id, pseudo, email, mot_de_passe_hash FROM php_utilisateurs WHERE email = :email AND est_actif = TRUE'
        );
        $requete->execute([':email' => $email]);
        $ligne = $requete->fetch();

        if ($ligne === false) {
            return null;
        }

        return new Utilisateur(
            (int) $ligne['id'],
            (string) $ligne['pseudo'],
            (string) $ligne['email'],
            (string) $ligne['mot_de_passe_hash']
        );
    }

    public function pseudoExiste(string $pseudo): bool
    {
        $requete = $this->pdo->prepare('SELECT 1 FROM php_utilisateurs WHERE LOWER(pseudo) = LOWER(:pseudo)');
        $requete->execute([':pseudo' => $pseudo]);

        return $requete->fetchColumn() !== false;
    }

    /**
     * Crée un compte et retourne son identifiant.
     * Retourne null si une contrainte d'unicité est violée (e-mail ou pseudo déjà pris).
     */
    public function creer(string $pseudo, string $email, string $motDePasseHash): ?int
    {
        try {
            $requete = $this->pdo->prepare(
                'INSERT INTO php_utilisateurs (pseudo, email, mot_de_passe_hash)
                 VALUES (:pseudo, :email, :hash) RETURNING id'
            );
            $requete->execute([
                ':pseudo' => $pseudo,
                ':email'  => $email,
                ':hash'   => $motDePasseHash,
            ]);

            return (int) $requete->fetchColumn();
        } catch (PDOException $erreur) {
            // Classe SQLSTATE 23 : violation de contrainte d'intégrité.
            if (str_starts_with((string) ($erreur->errorInfo[0] ?? ''), '23')) {
                return null;
            }
            throw $erreur;
        }
    }

    /** Retourne le compte actif correspondant à cet identifiant ; un compte désactivé est traité comme absent. */
    public function trouverParId(int $id): ?Utilisateur
    {
        $requete = $this->pdo->prepare(
            'SELECT id, pseudo, email, mot_de_passe_hash FROM php_utilisateurs WHERE id = :id AND est_actif = TRUE'
        );
        $requete->execute([':id' => $id]);
        $ligne = $requete->fetch();

        if ($ligne === false) {
            return null;
        }

        return new Utilisateur(
            (int) $ligne['id'],
            (string) $ligne['pseudo'],
            (string) $ligne['email'],
            (string) $ligne['mot_de_passe_hash']
        );
    }

    public function anonymiser(int $id, string $hash): void
    {
        $requete = $this->pdo->prepare(
            'UPDATE php_utilisateurs SET pseudo = :pseudo, email = :email, mot_de_passe_hash = :hash, est_actif = FALSE WHERE id = :id'
        );
        $requete->execute([
            ':pseudo' => 'Ancien joueur ' . $id,
            ':email' => 'supprime-' . $id . '@boggle.invalid',
            ':hash' => $hash,
            ':id' => $id,
        ]);
    }

    public function changerMotDePasse(int $id, string $motDePasseHash): void
    {
        $requete = $this->pdo->prepare('UPDATE php_utilisateurs SET mot_de_passe_hash = :hash WHERE id = :id');
        $requete->execute([':hash' => $motDePasseHash, ':id' => $id]);
    }

    /** Vérifie qu'un compte existe et reste actif. */
    public function estActif(int $id): bool
    {
        $requete = $this->pdo->prepare('SELECT 1 FROM php_utilisateurs WHERE id = :id AND est_actif = TRUE');
        $requete->execute([':id' => $id]);
        return $requete->fetchColumn() !== false;
    }

    public function profilParId(int $id): ?array
    {
        $requete = $this->pdo->prepare(
            'SELECT id, pseudo, email, date_creation FROM php_utilisateurs WHERE id = :id AND est_actif = TRUE'
        );
        $requete->execute([':id' => $id]);
        $ligne = $requete->fetch(PDO::FETCH_ASSOC);

        return $ligne === false ? null : $ligne;
    }

    public function profilPublicParPseudo(string $pseudo): ?array
    {
        $requete = $this->pdo->prepare(
            'SELECT pseudo, date_creation FROM php_utilisateurs WHERE LOWER(pseudo) = LOWER(:pseudo) AND est_actif = TRUE'
        );
        $requete->execute([':pseudo' => $pseudo]);
        $ligne = $requete->fetch(PDO::FETCH_ASSOC);

        return $ligne === false ? null : $ligne;
    }
}
