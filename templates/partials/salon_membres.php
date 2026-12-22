<?php
use Boogle\Core\Csrf;
use Boogle\Core\Router;
?>
<p class="carte-soustitre"><?= e(count($membres)) ?> / <?= e($salon['capacite_max']) ?> joueurs</p>
<ul>
    <?php foreach ($membres as $membre): ?>
        <li>
            <a class="lien" href="<?= e(Router::adresse('joueur', ['pseudo' => $membre['pseudo']])) ?>"><?= e($membre['pseudo']) ?></a>
            <?php if ($membre['createur']): ?>(créateur)<?php endif; ?>
            <?php if ($membre['moi']): ?>(vous)<?php endif; ?>
        </li>
    <?php endforeach; ?>
</ul>
<?php if ($estMembre): ?>
    <form method="post" action="/?page=salon-quitter">
        <?= Csrf::champ() ?>
        <input type="hidden" name="id" value="<?= e($salon['id']) ?>">
        <button class="bouton bouton--secondaire" type="submit">Quitter le salon</button>
    </form>
<?php elseif ($peutRejoindre): ?>
    <form method="post" action="/?page=salon-rejoindre">
        <?= Csrf::champ() ?>
        <input type="hidden" name="id" value="<?= e($salon['id']) ?>">
        <button class="bouton bouton--plein" type="submit">Rejoindre le salon</button>
    </form>
<?php elseif ($salon['statut'] === 'lance'): ?>
    <p>La partie de ce salon a commencé.</p>
<?php elseif ($complet): ?>
    <p>Ce salon est complet.</p>
<?php elseif ($dansUnAutreSalon): ?>
    <p>Vous êtes déjà dans un autre salon.</p>
<?php endif; ?>
