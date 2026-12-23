<?php
declare(strict_types=1);

namespace Boogle\Service;

final class ExemplesParties
{
    public static function liste(): array
    {
        return [
            ['date' => '20/12/2026 18:20', 'adversaires' => 'Solo', 'score' => 12, 'mots' => 10, 'statut' => 'Terminée', 'classe' => 'terminee'],
            ['date' => '18/12/2026 17:45', 'adversaires' => 'Solo', 'score' => 8, 'mots' => 7, 'statut' => 'Terminée', 'classe' => 'terminee'],
            ['date' => '15/12/2026 19:10', 'adversaires' => 'Solo', 'score' => 15, 'mots' => 12, 'statut' => 'Terminée', 'classe' => 'terminee'],
        ];
    }
}
