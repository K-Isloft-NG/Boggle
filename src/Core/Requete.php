<?php
declare(strict_types=1);

namespace Boogle\Core;

final class Requete
{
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
