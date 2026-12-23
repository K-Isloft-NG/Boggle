<?php
declare(strict_types=1);

namespace Boogle\Service;

use Closure;
use JsonException;

final class Mailer
{
    public const MOTIF_ADRESSE_UNIVERSITAIRE = '/^[^@\s]+@(edu\.)?univ-eiffel\.fr$/D';
    private const URL_API = 'https://tfressin.fr/elearning/api/v1/send';
    private readonly Closure $transport;

    public function __construct(?callable $transport = null)
    {
        $this->transport = $transport === null ? self::transporter(...) : Closure::fromCallable($transport);
    }

    public function envoyerReinitialisation(string $destinataire, string $lien): bool
    {
        $cle = getenv('RELAY_API_KEY');
        if ($cle === false || $cle === '') {
            error_log('Relais : variable RELAY_API_KEY absente');
            return false;
        }
        $destinataire = strtolower(trim($destinataire));
        if (preg_match(self::MOTIF_ADRESSE_UNIVERSITAIRE, $destinataire) !== 1) {
            error_log('Relais : destinataire hors domaines autorisés');
            return false;
        }
        if (mb_strlen($lien, 'UTF-8') > 1024 || !str_starts_with($lien, 'https://')) {
            error_log('Relais : lien invalide');
            return false;
        }

        try {
            $corps = json_encode(
                ['type' => 'password_reset', 'to' => $destinataire, 'link' => $lien],
                JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR
            );
        } catch (JsonException) {
            error_log('Relais : lien invalide');
            return false;
        }
        if (strlen($corps) > 2048) {
            error_log('Relais : code 413');
            return false;
        }

        $resultat = ($this->transport)($corps, $cle);
        $code = $resultat['code'];
        if ($code === 202) {
            return true;
        }
        if ($code === 0) {
            error_log('Relais : échec réseau');
            return false;
        }

        $erreur = $resultat['erreur'] ?? null;
        $message = 'Relais : code ' . $code;
        if (is_string($erreur) && preg_match('/^[a-z_]{1,40}$/D', $erreur) === 1) {
            $message .= ' (' . $erreur . ')';
        }
        $attente = $resultat['attente'] ?? null;
        if ($code === 429 && is_int($attente) && $attente >= 0) {
            $message .= ' retry-after ' . $attente;
        }
        error_log($message);
        return false;
    }

    private static function transporter(string $corps, string $cle): array
    {
        $curl = curl_init(self::URL_API);
        if ($curl === false) {
            return ['code' => 0, 'erreur' => null, 'attente' => null];
        }

        $attente = null;
        curl_setopt_array($curl, [
            CURLOPT_POST => true,
            CURLOPT_POSTFIELDS => $corps,
            CURLOPT_HTTPHEADER => ['Authorization: Bearer ' . $cle, 'Content-Type: application/json'],
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_TIMEOUT => 10,
            CURLOPT_HEADERFUNCTION => static function ($handle, string $ligne) use (&$attente): int {
                if (preg_match('/^Retry-After:\s*(\d+)\s*$/iD', trim($ligne), $match) === 1) {
                    $attente = (int) $match[1];
                }
                return strlen($ligne);
            },
        ]);
        $reponse = curl_exec($curl);
        $code = $reponse === false ? 0 : (int) curl_getinfo($curl, CURLINFO_RESPONSE_CODE);
        curl_close($curl);

        $json = is_string($reponse) ? json_decode($reponse, true) : null;
        $erreur = is_array($json) && is_string($json['error'] ?? null) ? $json['error'] : null;
        return ['code' => $code, 'erreur' => $erreur, 'attente' => $attente];
    }
}
