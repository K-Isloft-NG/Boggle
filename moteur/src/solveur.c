#include <assert.h>
#include <stdlib.h>
#include "codes.h"
#include "solveur.h"

// Avance dans le Trie avec toutes les lettres de la case, puis essaie ses voisins.
static void explorer(ContexteSolveur *ctx, int indice, int tete, FILE *sortie) {
    assert(ctx != NULL);
    assert(sortie != NULL);
    const Grille *g = ctx->grille;
    assert(indice >= 0 && indice < g->hauteur * g->largeur);

    const char *texte = g->cases[indice];
    CelluleLex cellule;
    int n = tete;
    for (int i = 0; texte[i] != '\0'; i++) {
        int resultat = chercher_lettre(ctx->fichier, ctx->entete, n, texte[i], &n, &cellule);
        if (resultat == ERREUR_CONTENU) {
            ctx->erreur = 1;
            return;
        }
        if (resultat == LEX_ABSENT) return;
        if (texte[i + 1] != '\0') n = cellule.fils;
    }

    int debut = ctx->nbLettres;
    for (int i = 0; texte[i] != '\0'; i++) {
        ctx->mot[ctx->nbLettres++] = texte[i];
    }
    ctx->mot[ctx->nbLettres] = '\0';

    if (cellule.finDeMot && ctx->nbLettres >= ctx->minimum && !ctx->trouve[n]) {
        ctx->trouve[n] = 1;
        if (ctx->nbMots > 0) fprintf(sortie, " ");
        fprintf(sortie, "%s", ctx->mot);
        ctx->nbMots++;
    }

    if (cellule.fils != ABSENT_LEX) {
        ctx->utilise[indice] = 1;
        for (int k = 0; k < 9 && !ctx->erreur; k++) {
            int voisin = voisin_grille(g, indice, k);
            if (voisin >= 0 && !ctx->utilise[voisin]) {
                explorer(ctx, voisin, cellule.fils, sortie);
            }
        }
        ctx->utilise[indice] = 0;
    }

    ctx->nbLettres = debut;
    ctx->mot[debut] = '\0';
}

// Prépare les tableaux de travail avant d'essayer tous les départs.
int resoudre(FILE *fichier, const EnteteLex *h, const Grille *g,
             int minimum, FILE *sortie) {
    assert(fichier != NULL && h != NULL);
    assert(g != NULL && g->cases != NULL);
    assert(sortie != NULL);
    assert(h->nbCellules > 0);
    assert(g->hauteur >= 1 && g->hauteur <= 1000);
    assert(g->largeur >= 1 && g->largeur <= 1000);

    int nombre = g->hauteur * g->largeur;
    size_t nbCases = (size_t) nombre;
    ContexteSolveur ctx = {fichier, h, g, minimum, NULL, NULL, NULL, 0, 0, 0};
    ctx.utilise = calloc(nbCases, sizeof(*ctx.utilise));
    // Marque les mots déjà affichés par le numéro de leur cellule finale.
    ctx.trouve = calloc((size_t) h->nbCellules, sizeof(*ctx.trouve));
    ctx.mot = calloc(2 * nbCases + 1, sizeof(*ctx.mot));

    int resultat = -1;
    if (ctx.utilise != NULL && ctx.trouve != NULL && ctx.mot != NULL) {
        for (int indice = 0; indice < nombre && !ctx.erreur; indice++) {
            explorer(&ctx, indice, 0, sortie);
        }
        if (!ctx.erreur) {
            fprintf(sortie, "\n");
            resultat = ctx.nbMots;
        }
    }

    free(ctx.mot);
    free(ctx.trouve);
    free(ctx.utilise);
    return resultat;
}
