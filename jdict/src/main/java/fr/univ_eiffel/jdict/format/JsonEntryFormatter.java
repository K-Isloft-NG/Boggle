package fr.univ_eiffel.jdict.format;

/** Affiche la ligne JSON dans sa forme d'origine. */
public final class JsonEntryFormatter implements EntryFormatter {
    /** Crée un formateur qui restitue les entrées en JSON. */
    public JsonEntryFormatter() {
    }

    /**
     * Ajoute le séparateur de ligne au JSON d'origine.
     *
     * @param jsonLine objet JSON représentant une entrée
     * @return ligne JSON d'origine suivie d'un LF
     */
    @Override
    public String format(String jsonLine) {
        return jsonLine + "\n";
    }
}
