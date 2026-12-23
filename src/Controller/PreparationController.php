<?php
declare(strict_types=1);

namespace Boogle\Controller;

use Boogle\Core\View;

final class PreparationController
{
    public function afficher(): void
    {
        View::rendre('en_preparation', ['titre' => 'Grille en préparation']);
    }
}
