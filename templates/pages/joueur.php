<?php
/** @var array{pseudo: string, inscription: string} $profil */
?>
<section class="carte carte--centree">
    <h1><?= e($profil['pseudo']) ?></h1>
    <p>Inscrit le <?= e($profil['inscription']) ?></p>
</section>
