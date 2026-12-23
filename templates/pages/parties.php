<?php
/**
 * @var list<array{id: int, date: string, adversaires: string, score: int, mots: int, statut: string, classe: string}> $parties
 * @var bool $indisponible
 */

use Boogle\Core\Csrf;

?>
<section class="tableau-de-bord">
    <div class="entete-page">
        <div>
            <h1>Vos parties</h1>
            <?php if ($exemples ?? false): ?>
                <p class="carte-soustitre">Exemples fictifs : vos vraies parties apparaîtront ici avec le jeu.</p>
            <?php endif; ?>
            <?php if (!$indisponible && $parties === []): ?>
                <p class="carte-soustitre">Aucune partie jouée pour l’instant.</p>
            <?php elseif (!$indisponible): ?>
                <p class="carte-soustitre"><?= e(count($parties)) ?> <?= e(count($parties) === 1 ? 'partie' : 'parties') ?></p>
            <?php endif; ?>
        </div>
        <?php if ($parties !== [] || $indisponible): ?>
            <?php if (getenv('JEU_ACTIVE') === '1'): ?>
            <form method="post" action="/?page=nouvelle-partie">
                <?= Csrf::champ() ?>
                <button class="bouton bouton--plein" type="submit">Nouvelle partie</button>
            </form>
            <?php else: ?>
                <a class="bouton bouton--plein" href="/?page=grille-en-preparation">Nouvelle partie</a>
            <?php endif; ?>
        <?php endif; ?>
    </div>

    <?php if ($indisponible): ?>
        <div class="carte">
            <p>L’historique est momentanément indisponible. Réessayez dans quelques instants.</p>
        </div>
    <?php elseif ($parties === []): ?>
        <div class="carte etat-vide">
            <div class="grille grille--vide" aria-hidden="true">
                <?php for ($i = 0; $i < 16; $i++): ?><span class="de"></span><?php endfor; ?>
            </div>
            <h2>Votre grille vous attend</h2>
            <p>Lancez votre première partie : 16 lettres, trois minutes, autant de mots que possible. Elle apparaîtra ici.</p>
            <?php if (getenv('JEU_ACTIVE') === '1'): ?>
            <form method="post" action="/?page=nouvelle-partie">
                <?= Csrf::champ() ?>
                <button class="bouton bouton--plein" type="submit">Nouvelle partie</button>
            </form>
            <?php else: ?>
                <a class="bouton bouton--plein" href="/?page=grille-en-preparation">Nouvelle partie</a>
            <?php endif; ?>
        </div>
    <?php else: ?>
        <div class="carte carte--tableau">
            <table class="tableau">
                <caption class="sr-seulement">Liste de vos parties</caption>
                <thead>
                    <tr>
                        <th scope="col">Date</th>
                        <th scope="col">Adversaires</th>
                        <th scope="col" class="nombre">Score</th>
                        <th scope="col" class="nombre">Mots trouvés</th>
                        <th scope="col">Statut</th>
                    </tr>
                </thead>
                <tbody>
                    <?php foreach ($parties as $partie): ?>
                        <tr>
                            <td class="mono"><?= e($partie['date']) ?></td>
                            <td><?= e($partie['adversaires']) ?></td>
                            <td class="nombre mono"><?= e($partie['score']) ?></td>
                            <td class="nombre mono"><?= e($partie['mots']) ?></td>
                            <td><span class="statut statut--<?= e($partie['classe']) ?>"><?= e($partie['statut']) ?></span></td>
                        </tr>
                    <?php endforeach; ?>
                </tbody>
            </table>
        </div>
    <?php endif; ?>
</section>
