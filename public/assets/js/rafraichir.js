for (const conteneur of document.querySelectorAll('[data-rafraichir]')) {
    const adresse = conteneur.dataset.rafraichir;
    const valeur = Number(conteneur.dataset.intervalle);
    const intervalle = Number.isFinite(valeur) && valeur > 0 ? valeur : 2000;
    let parent = conteneur.parentElement;
    while (parent && !parent.querySelector('[data-indicateur]')) {
        parent = parent.parentElement;
    }
    const indicateur = (parent || document).querySelector('[data-indicateur]');
    const defilerEnBas = conteneur.getAttribute('data-defilement') === 'bas';
    if (defilerEnBas) conteneur.scrollTop = conteneur.scrollHeight;
    let delai = intervalle;
    let prochain;
    let dernierTexte = null;
    let enCours = false;
    let arrete = false;

    function programmer() {
        prochain = setTimeout(rafraichir, document.hidden ? 10000 : delai);
    }

    async function rafraichir() {
        if (enCours || arrete) return;
        enCours = true;
        const controleur = new AbortController();
        const expiration = setTimeout(() => controleur.abort(), 8000);
        try {
            const reponse = await fetch(adresse, { credentials: 'same-origin', cache: 'no-store', signal: controleur.signal });
            if (reponse.redirected || [401, 403, 404].includes(reponse.status)) {
                arrete = true;
                window.location.reload();
                return;
            }
            if (!reponse.ok) throw new Error('Fragment indisponible');
            const texte = await reponse.text();
            if (texte !== dernierTexte) {
                // Comparer aussi le premier fragment au contenu déjà rendu par le serveur.
                const initial = dernierTexte === null ? document.createRange().createContextualFragment(texte) : null;
                const identique = initial && initial.childNodes.length === conteneur.childNodes.length
                    && Array.from(initial.childNodes).every((noeud, i) => noeud.isEqualNode(conteneur.childNodes[i]));
                if (!identique) {
                    const enBas = defilerEnBas && conteneur.scrollHeight - conteneur.scrollTop - conteneur.clientHeight < 24;
                    // Le fragment provient du serveur et les données de joueurs y sont échappées.
                    conteneur.innerHTML = texte;
                    if (enBas) conteneur.scrollTop = conteneur.scrollHeight;
                }
                dernierTexte = texte;
            }
            if (indicateur) indicateur.hidden = true;
            delai = intervalle;
        } catch {
            if (indicateur) indicateur.hidden = false;
            delai = Math.min(10000, delai * 2);
        } finally {
            clearTimeout(expiration);
            enCours = false;
            if (!arrete) programmer();
        }
    }

    document.addEventListener('visibilitychange', () => {
        if (arrete || enCours) return;
        clearTimeout(prochain);
        if (document.hidden) programmer();
        else rafraichir();
    });
    programmer();
}
