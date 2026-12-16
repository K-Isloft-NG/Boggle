#pragma once

#include "grille.h"
#include "lex.h"

// Partage la grille, le Trie et l'état courant entre les appels récursifs.
typedef struct {
    FILE *fichier;
    const EnteteLex *entete;
    const Grille *grille;
    int minimum;
    char *utilise;
    char *trouve;
    char *mot;
    int nbLettres;
    int nbMots;
    int erreur;
} ContexteSolveur;

// Affiche les mots trouvés et renvoie leur nombre, ou -1 en cas d'erreur.
int resoudre(FILE *fichier, const EnteteLex *h, const Grille *g,
             int minimum, FILE *sortie);
