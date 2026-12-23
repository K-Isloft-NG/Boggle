<?php
use Boogle\Core\Router;
?>
<?php if ($messages === []): ?>
    <p class="aide">Aucun message pour l’instant.</p>
<?php else: ?>
    <ul class="discussion-liste">
        <?php foreach ($messages as $message): ?>
            <li class="discussion-message<?= e($message['moi'] ? ' discussion-message--moi' : '') ?>">
                <span class="mono"><?= e($message['heure']) ?></span>
                <a class="lien" href="<?= e(Router::adresse('joueur', ['pseudo' => $message['pseudo']])) ?>"><?= e($message['pseudo']) ?></a>
                <?php if ($message['moi']): ?>(vous)<?php endif; ?> :
                <?= e($message['texte']) ?>
            </li>
        <?php endforeach; ?>
    </ul>
<?php endif; ?>
