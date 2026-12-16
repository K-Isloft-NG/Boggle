#include <stdio.h>
#include "author.h"
#include "codes.h"
#include "solveur.h"

// Ouvre le dictionnaire et affiche les mots de la grille.
int main(int argc, char *argv[]) {
    if (traiter_auteur(argc, argv)) return CODE_RETOUR_AUTEUR;
    if (argc < 6) {
        fprintf(stderr, "Usage : solve dictionnaire.lex minimum hauteur largeur case...\n");
        return ERREUR_PARAMETRES;
    }

    int minimum, hauteur, largeur;
    if (!lire_entier(argv[2], &minimum) ||
        !lire_entier(argv[3], &hauteur) ||
        !lire_entier(argv[4], &largeur) || argc != 5 + hauteur * largeur) {
        fprintf(stderr, "Minimum, dimensions ou nombre de cases invalide\n");
        return ERREUR_PARAMETRES;
    }

    Grille grille;
    int resultat = construire_grille(&grille, hauteur, largeur, &argv[5]);
    if (resultat != 0) {
        fprintf(stderr, "Une case est invalide\n");
        return resultat;
    }

    FILE *fichier = fopen(argv[1], "rb");
    if (fichier == NULL) {
        fprintf(stderr, "Dictionnaire inaccessible : %s\n", argv[1]);
        return ERREUR_FICHIER;
    }

    EnteteLex entete;
    if (lire_entete(fichier, &entete) != 0) {
        fclose(fichier);
        fprintf(stderr, "Impossible de charger le dictionnaire : %s\n", argv[1]);
        return ERREUR_CONTENU;
    }

    int nbMots = resoudre(fichier, &entete, &grille, minimum, stdout);
    int fermeture = fclose(fichier);
    if (nbMots < 0) {
        fprintf(stderr, "Dictionnaire corrompu ou mémoire insuffisante : %s\n", argv[1]);
        return ERREUR_CONTENU;
    }
    if (fermeture != 0) {
        fprintf(stderr, "Impossible de charger le dictionnaire : %s\n", argv[1]);
        return ERREUR_FICHIER;
    }
    return 0;
}
