<?php
use Boogle\Core\Router;
use Boogle\Core\View;
?>
<section>
    <div class="entete-page">
        <div>
            <h1><?= e($salon['nom']) ?></h1>
            <p class="carte-soustitre">Créé par <?= e($salon['createur_pseudo']) ?></p>
        </div>
    </div>
    <div class="carte">
        <div data-rafraichir="<?= e(Router::adresse('salon-fragment', ['id' => $salon['id']])) ?>" data-intervalle="2000"><?= View::fragment(
            'salon_membres', compact('salon', 'membres', 'estMembre', 'peutRejoindre', 'complet', 'dansUnAutreSalon')
        ) ?></div>
        <p class="aide" data-indicateur hidden>Connexion perdue, nouvelle tentative…</p>
    </div>
    <p><a class="lien" href="/?page=salons">Tous les salons</a></p>
</section>
<script src="/assets/js/rafraichir.js" defer></script>
