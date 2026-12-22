<?php
use Boogle\Core\Csrf;
use Boogle\Core\Router;
?>
<?php if ($salons === []): ?>
    <div class="carte etat-vide">Aucun salon ouvert pour l’instant. Créez le premier.</div>
<?php else: ?>
    <div class="carte carte--tableau">
        <table class="tableau">
            <caption class="sr-seulement">Liste des salons ouverts</caption>
            <thead>
                <tr>
                    <th scope="col">Salon</th>
                    <th scope="col">Créé par</th>
                    <th scope="col">Joueurs</th>
                    <th scope="col">Action</th>
                </tr>
            </thead>
            <tbody>
                <?php foreach ($salons as $salon): ?>
                    <tr>
                        <td><?= e($salon['nom']) ?></td>
                        <td><?= e($salon['createur_pseudo']) ?></td>
                        <td class="nombre mono"><?= e($salon['nb_membres']) ?> / <?= e($salon['capacite_max']) ?></td>
                        <td>
                            <?php if ($monSalonId === (int) $salon['id']): ?>
                                <a class="lien" href="<?= e(Router::adresse('salon', ['id' => $salon['id']])) ?>">Ouvrir</a>
                            <?php elseif ($salon['nb_membres'] >= $salon['capacite_max']): ?>
                                <span class="statut">Complet</span>
                            <?php elseif ($monSalonId !== null): ?>
                                Déjà dans un salon
                            <?php else: ?>
                                <form method="post" action="/?page=salon-rejoindre">
                                    <?= Csrf::champ() ?>
                                    <input type="hidden" name="id" value="<?= e($salon['id']) ?>">
                                    <button class="bouton bouton--secondaire" type="submit">Rejoindre</button>
                                </form>
                            <?php endif; ?>
                        </td>
                    </tr>
                <?php endforeach; ?>
            </tbody>
        </table>
    </div>
<?php endif; ?>
