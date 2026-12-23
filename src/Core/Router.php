<?php
declare(strict_types=1);

namespace Boogle\Core;

use Closure;
use Throwable;

/**
 * Contrôleur frontal : seules les pages déclarées dans la liste blanche sont accessibles.
 * Le nom de page reçu dans l'URL n'est jamais utilisé comme chemin de fichier.
 */
final class Router
{
    private readonly ?Closure $controleCompte;

    /**
     * @param array<string, array{controleur: class-string, actions: array<string, string>, prive: bool, jeu?: bool}> $routes
     *        actions : méthode HTTP => méthode du contrôleur
     */
    public function __construct(private readonly array $routes, ?callable $controleCompte = null)
    {
        $this->controleCompte = $controleCompte === null ? null : Closure::fromCallable($controleCompte);
    }

    public function decisionCompte(bool $prive, ?int $identifiant): string
    {
        if (!$prive || $this->controleCompte === null) {
            return 'autorise';
        }
        if ($identifiant === null) {
            return 'inactif';
        }
        try {
            return ($this->controleCompte)($identifiant) ? 'autorise' : 'inactif';
        } catch (Throwable) {
            return 'indisponible';
        }
    }

    public function routeDisponible(array $route): bool
    {
        return !($route['jeu'] ?? false) || Config::jeuActif();
    }

    public function repartir(): void
    {
        $page = $_GET['page'] ?? 'accueil';
        if (!is_string($page) || !isset($this->routes[$page]) || !$this->routeDisponible($this->routes[$page])) {
            View::rendre('erreur', [
                'titre'   => 'Page introuvable',
                'message' => 'Cette page n’existe pas.',
            ], 404);
            return;
        }

        $route = $this->routes[$page];
        $methode = $_SERVER['REQUEST_METHOD'] ?? 'GET';
        if ($methode === 'HEAD') {
            $methode = 'GET';
        }

        if (!isset($route['actions'][$methode])) {
            header('Allow: ' . implode(', ', array_keys($route['actions'])));
            View::rendre('erreur', [
                'titre'   => 'Méthode non autorisée',
                'message' => 'Cette action n’est pas autorisée.',
            ], 405);
            return;
        }

        if ($route['prive'] && !Session::estConnecte()) {
            Session::ajouterMessage('info', 'Connectez-vous pour accéder à cette page.');
            self::rediriger('accueil');
        }

        $decision = $this->decisionCompte($route['prive'], Session::utilisateurId());
        if ($decision === 'inactif') {
            Session::deconnecter();
            Session::demarrer();
            Session::ajouterMessage('info', 'Votre session a pris fin. Connectez-vous à nouveau.');
            self::rediriger('accueil');
        }
        if ($decision === 'indisponible') {
            View::rendre('erreur', ['titre' => 'Service indisponible', 'message' => 'Réessayez dans quelques instants.'], 503);
            return;
        }

        // Vérification centralisée : aucun formulaire POST ne peut y échapper.
        if ($methode === 'POST') {
            Csrf::verifier();
        }

        $controleur = new $route['controleur']();
        $controleur->{$route['actions'][$methode]}();
    }

    /** Redirection 303 : après un POST, le navigateur rechargera la page suivante en GET. */
    public static function rediriger(string $page, array $parametres = []): never
    {
        header('Location: ' . self::adresse($page, $parametres), true, 303);
        exit;
    }

    /** @param array<string|int, string|int> $parametres */
    public static function adresse(string $page, array $parametres = []): string
    {
        $requete = http_build_query($parametres, '', '&', PHP_QUERY_RFC3986);
        return '/?page=' . rawurlencode($page) . ($requete === '' ? '' : '&' . $requete);
    }
}
