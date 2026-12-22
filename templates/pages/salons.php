<?php
use Boogle\Core\Csrf;
use Boogle\Core\Router;
use Boogle\Core\View;
?>
<section>
    <div class="entete-page">
        <div>
            <h1>Salons</h1>
            <p class="carte-soustitre">Créez un salon ou rejoignez des joueurs.</p>
        </div>
    </div>
    <div class="carte">
        <?php if ($monSalon !== null): ?>
            <p>Vous êtes dans le salon « <a class="lien" href="<?= e(Router::adresse('salon', ['id' => $monSalon['id']])) ?>"><?= e($monSalon['nom']) ?></a> ».</p>
        <?php else: ?>
            <form method="post" action="/?page=salon-creer">
                <?= Csrf::champ() ?>
                <div class="champ">
                    <label for="nom-salon">Nom du salon</label>
                    <input type="text" id="nom-salon" name="nom" maxlength="30" required autocomplete="off">
                </div>
                <button class="bouton bouton--plein" type="submit">Créer un salon</button>
            </form>
        <?php endif; ?>
    </div>
    <div data-rafraichir="/?page=salons-fragment" data-intervalle="2000"><?= View::fragment('salons_liste', [
        'salons' => $salons, 'monSalonId' => $monSalon['id'] ?? null,
    ]) ?></div>
    <p class="aide" data-indicateur hidden>Connexion perdue, nouvelle tentative…</p>
</section>
<script src="/assets/js/rafraichir.js" defer></script>
