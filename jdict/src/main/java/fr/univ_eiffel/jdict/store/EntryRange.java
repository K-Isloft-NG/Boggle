package fr.univ_eiffel.jdict.store;

/**
 * Délimite les octets d'une entrée avec deux bornes inclusives.
 *
 * @param start position du premier octet
 * @param end position du dernier octet, incluse
 */
public record EntryRange(int start, int end) {
    /**
     * Vérifie l'ordre et la valeur des bornes.
     *
     * @param start position du premier octet
     * @param end position du dernier octet, incluse
     * @throws IllegalArgumentException si le début est négatif ou si la fin précède le début
     */
    public EntryRange {
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("Les bornes de l'entree sont invalides.");
        }
    }

    /**
     * Renvoie le nombre d'octets entre les deux bornes inclusives.
     *
     * @return nombre d'octets de la plage
     */
    public int length() {
        return end - start + 1;
    }
}
