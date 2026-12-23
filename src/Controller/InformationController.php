<?php
declare(strict_types=1);

namespace Boogle\Controller;

use Boogle\Core\View;

/** Pages d'information sur les données personnelles et les mentions légales. */
final class InformationController
{
    public function confidentialite(): void
    {
        View::rendre('confidentialite', ['titre' => 'Confidentialité']);
    }

    public function mentionsLegales(): void
    {
        View::rendre('mentions_legales', ['titre' => 'Mentions légales']);
    }
}
