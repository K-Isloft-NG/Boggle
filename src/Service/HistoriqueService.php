<?php
declare(strict_types=1);

namespace Boogle\Service;

use Boogle\Repository\PartieRepository;
use DateTimeImmutable;
use DateTimeZone;

final class HistoriqueService
{
    public function __construct(private readonly PartieRepository $depot)
    {
    }

    public function partiesDuJoueur(int $idUtilisateur): array
    {
        $resultat = [];
        $fuseau = new DateTimeZone(ReglesJeu::FUSEAU_AFFICHAGE);
        foreach ($this->depot->partiesDuJoueur($idUtilisateur) as $ligne) {
            // Une partie en attente n'a pas encore de date de début.
            $date = $ligne['date_debut'] === null
                ? '-'
                : (new DateTimeImmutable($ligne['date_debut']))->setTimezone($fuseau)->format('d/m/Y H:i');
            $adversaires = $ligne['adversaires'];
            $adversaires = $adversaires === null || trim($adversaires) === ''
                ? 'Solo'
                : implode(', ', array_map('trim', explode(',', $adversaires)));
            [$statut, $classe] = match ($ligne['statut']) {
                'terminee' => ['Terminée', 'terminee'],
                'annulee' => ['Abandonnée', 'abandonnee'],
                'en_cours' => ['En cours', 'en-cours'],
                'en_attente' => ['En attente', 'en-cours'],
                default => [$ligne['statut'], 'en-cours'],
            };
            $resultat[] = [
                'id' => (int) $ligne['id_partie'],
                'date' => $date,
                'adversaires' => $adversaires,
                'score' => (int) $ligne['score'],
                'mots' => (int) $ligne['mots_trouves'],
                'statut' => $statut,
                'classe' => $classe,
            ];
        }

        return $resultat;
    }
}
