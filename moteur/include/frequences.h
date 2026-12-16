#pragma once

#include "codes.h"

// Un symbole et son poids dans le tirage.
typedef struct {
    char texte[3];
    int poids;
} Symbole;

// Tableau des symboles et somme de leurs poids.
typedef struct {
    Symbole *symboles;
    int nombre;
    int total;
} TableFrequences;

// Charge et vérifie les fréquences depuis un fichier.
int charger_frequences(const char *chemin, TableFrequences *table);

// Calcule une graine différente à chaque appel du programme.
unsigned int graine_aleatoire(void);

// Tire un symbole selon son poids.
const char *tirer_symbole(const TableFrequences *table);

// Libère le tableau des symboles.
void liberer_frequences(TableFrequences *table);
