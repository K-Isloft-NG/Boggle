package fr.univ_eiffel.jdict.store;

import java.util.Objects;

/**
 * Associe un titre à la position de ses premier et dernier octets.
 *
 * @param title titre exact de l'entrée
 * @param start position du premier octet
 * @param end position du dernier octet, incluse
 */
public record IndexEntry(String title, int start, int end) {
    /**
     * Vérifie que le titre et les positions sont valides.
     *
     * @param title titre exact de l'entrée
     * @param start position du premier octet
     * @param end position du dernier octet, incluse
     * @throws NullPointerException si le titre est absent
     * @throws IllegalArgumentException si le début est négatif ou si la fin précède le début
     */
    public IndexEntry {
        Objects.requireNonNull(title, "Le titre est obligatoire.");
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("Les positions sont invalides.");
        }
    }
}
