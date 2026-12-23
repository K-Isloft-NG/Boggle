<?php
use Boogle\Core\Csrf;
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
    <?php if ($estMembre): ?>
        <section class="carte">
            <h2>Discussion</h2>
            <div class="discussion" role="log" aria-label="Messages du salon" tabindex="0"
                 data-rafraichir="<?= e(Router::adresse('salon-messages', ['id' => $salon['id']])) ?>"
                 data-intervalle="2000" data-defilement="bas"><p class="aide">Chargement des messages…</p></div>
            <p class="aide" data-indicateur hidden>Connexion perdue, nouvelle tentative…</p>
            <form method="post" action="/?page=salon-message-envoyer">
                <?= Csrf::champ() ?>
                <input type="hidden" name="id" value="<?= e($salon['id']) ?>">
                <div class="champ">
                    <label for="message">Votre message</label>
                    <input id="message" name="message" type="text" maxlength="300" required autocomplete="off">
                </div>
                <button class="bouton bouton--plein" type="submit">Envoyer</button>
            </form>
        </section>
    <?php endif; ?>
    <p><a class="lien" href="/?page=salons">Tous les salons</a></p>
</section>
<script src="/assets/js/rafraichir.js" defer></script>
