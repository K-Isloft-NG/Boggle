package fr.univ_eiffel.jdict.export;

import java.util.Objects;

/**
 * Représente une case du moteur et son poids de tirage.
 *
 * @param element lettre ou digramme représenté par la case
 * @param weight poids de tirage strictement positif
 */
public record CharWeight(String element, int weight) {
    /**
     * Vérifie que le texte de la case est présent et que son poids est positif.
     *
     * @param element texte de la case
     * @param weight poids de tirage
     * @throws NullPointerException si le texte de la case est absent
     * @throws IllegalArgumentException si le poids est inférieur à un
     */
    public CharWeight {
        Objects.requireNonNull(element);
        if (weight < 1) {
            throw new IllegalArgumentException("Le poids doit etre positif.");
        }
    }
}
