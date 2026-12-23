<?php
declare(strict_types=1);

namespace Boogle\Core;

/** Informations lues dans la requête HTTP. */
final class Requete
{
    public static function estHttps(): bool
    {
        // Derrière le proxy de Render, le protocole d'origine est dans X-Forwarded-Proto.
        return (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
            || ($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') === 'https';
    }

    public static function adresseIp(): string
    {
        $transmise = $_SERVER['HTTP_X_FORWARDED_FOR'] ?? '';
        if (is_string($transmise) && $transmise !== '') {
            $adresses = array_map('trim', explode(',', $transmise));
            $derniere = end($adresses);
            if ($derniere !== false && filter_var($derniere, FILTER_VALIDATE_IP) !== false) {
                return $derniere;
            }
        }

        return (string) ($_SERVER['REMOTE_ADDR'] ?? '0.0.0.0');
    }
}
