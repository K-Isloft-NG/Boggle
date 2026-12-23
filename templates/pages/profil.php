<?php
/**
 * @var array{pseudo: string, email: string, inscription: string} $profil
 * @var array<string, string> $erreurs
 * @var ?string $erreurGenerale
 */
use Boogle\Core\Csrf;
?>
<section class="carte carte--auth carte--centree">
    <h1>Mon profil</h1>
    <p>Pseudo : <?= e($profil['pseudo']) ?></p>
    <p>Adresse e-mail : <?= e($profil['email']) ?></p>
    <p>Inscrit le <?= e($profil['inscription']) ?></p>
    <h2>Changer de mot de passe</h2>
    <?php if ($erreurGenerale !== null): ?>
        <p class="message message--erreur" role="alert"><?= e($erreurGenerale) ?></p>
    <?php elseif ($erreurs !== []): ?>
        <p class="message message--erreur" role="alert">Corrigez les points signalés ci-dessous.</p>
    <?php endif; ?>
    <form method="post" action="/?page=profil-mot-de-passe">
        <?= Csrf::champ() ?>
        <div class="champ">
            <label for="profil-actuel">Mot de passe actuel</label>
            <input type="password" id="profil-actuel" name="mot_de_passe_actuel" autocomplete="current-password" required
                   <?= isset($erreurs['actuel']) ? 'aria-invalid="true" aria-describedby="erreur-profil-actuel"' : '' ?>>
            <?php if (isset($erreurs['actuel'])): ?>
                <p class="champ-erreur" id="erreur-profil-actuel"><?= e($erreurs['actuel']) ?></p>
            <?php endif; ?>
        </div>
        <div class="champ">
            <label for="profil-mdp">Nouveau mot de passe</label>
            <p class="aide" id="aide-profil-mdp">12 caractères minimum, avec au moins une minuscule, une majuscule, un chiffre et un caractère spécial.</p>
            <input type="password" id="profil-mdp" name="mot_de_passe" minlength="12" maxlength="72" autocomplete="new-password" required
                   aria-describedby="aide-profil-mdp<?= isset($erreurs['mot_de_passe']) ? ' erreur-profil-mdp' : '' ?>"
                   <?= isset($erreurs['mot_de_passe']) ? 'aria-invalid="true"' : '' ?>>
            <?php if (isset($erreurs['mot_de_passe'])): ?>
                <p class="champ-erreur" id="erreur-profil-mdp"><?= e($erreurs['mot_de_passe']) ?></p>
            <?php endif; ?>
        </div>
        <div class="champ">
            <label for="profil-confirmation">Confirmer le mot de passe</label>
            <input type="password" id="profil-confirmation" name="confirmation" minlength="12" maxlength="72" autocomplete="new-password" required
                   <?= isset($erreurs['confirmation']) ? 'aria-invalid="true" aria-describedby="erreur-profil-confirmation"' : '' ?>>
            <?php if (isset($erreurs['confirmation'])): ?>
                <p class="champ-erreur" id="erreur-profil-confirmation"><?= e($erreurs['confirmation']) ?></p>
            <?php endif; ?>
        </div>
        <button class="bouton bouton--plein" type="submit">Enregistrer</button>
    </form>
    <h2>Mes données</h2>
    <p>Vous pouvez télécharger vos données (compte, parties, messages) dans un fichier JSON.</p>
    <a class="bouton bouton--secondaire" href="/?page=profil-export">Télécharger mes données</a>
    <h2>Supprimer mon compte</h2>
    <p>La suppression est définitive. Votre pseudo, votre adresse e-mail et vos messages sont effacés ; vos parties restent, sans votre pseudo ni votre adresse e-mail, sous le nom « Ancien joueur ».</p>
    <form method="post" action="/?page=profil-supprimer">
        <?= Csrf::champ() ?>
        <div class="champ">
            <label for="profil-suppression">Mot de passe actuel</label>
            <input type="password" id="profil-suppression" name="mot_de_passe_suppression" autocomplete="current-password" required
                   <?= isset($erreurs['suppression']) ? 'aria-invalid="true" aria-describedby="erreur-profil-suppression"' : '' ?>>
            <?php if (isset($erreurs['suppression'])): ?>
                <p class="champ-erreur" id="erreur-profil-suppression"><?= e($erreurs['suppression']) ?></p>
            <?php endif; ?>
        </div>
        <div class="champ">
            <label><input type="checkbox" name="confirmer" value="1" required> Je comprends que cette suppression est définitive.</label>
        </div>
        <button class="bouton bouton--secondaire" type="submit">Supprimer mon compte</button>
    </form>
</section>
