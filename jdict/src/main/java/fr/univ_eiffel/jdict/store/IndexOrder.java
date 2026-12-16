package fr.univ_eiffel.jdict.store;

/** Définit l'ordre des entrées du dictionnaire dans l'index. */
public final class IndexOrder {
    private IndexOrder() {
    }

    /**
     * Compare les formes normalisées, puis les titres d'origine.
     *
     * @param keyA clé normalisée de la première entrée
     * @param titleA titre exact de la première entrée
     * @param keyB clé normalisée de la seconde entrée
     * @param titleB titre exact de la seconde entrée
     * @return valeur négative, nulle ou positive selon l'ordre des entrées
     */
    public static int compare(String keyA, String titleA, String keyB, String titleB) {
        int comparison = keyA.compareTo(keyB);
        return comparison == 0 ? titleA.compareTo(titleB) : comparison;
    }
}
