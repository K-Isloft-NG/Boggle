package fr.univ_eiffel;

/** Permet la commande java fr.univ_eiffel.DictionaryMaker. */
public final class DictionaryMaker {
    private DictionaryMaker() {
    }

    /**
     * Transmet les arguments au programme JDict.
     *
     * @param args code de langue et chemin de base transmis à {@link fr.univ_eiffel.jdict.DictionaryMaker}
     */
    public static void main(String[] args) {
        fr.univ_eiffel.jdict.DictionaryMaker.main(args);
    }
}
