package fr.univ_eiffel.jdict.search;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Représente un mot recherché et son format d'affichage.
 *
 * @param word mot recherché sans préfixe de format
 * @param yaml indication du format YAML
 */
public record SearchQuery(String word, boolean yaml) {
    /**
     * Refuse un mot vide.
     *
     * @param word mot recherché
     * @param yaml indication du format YAML
     * @throws IllegalArgumentException si le mot est vide
     */
    public SearchQuery {
        if (word.isEmpty()) {
            throw new IllegalArgumentException("Requete vide");
        }
    }

    /**
     * Reconnaît le préfixe yaml: et conserve le mot tel qu'il est saisi.
     *
     * @param text texte de la requête, précédé éventuellement de {@code yaml:}
     * @return mot à chercher et format de sortie
     * @throws IllegalArgumentException si le mot est vide
     */
    public static SearchQuery parse(String text) {
        if (text.startsWith("yaml:")) {
            return new SearchQuery(text.substring("yaml:".length()), true);
        }
        return new SearchQuery(text, false);
    }

    /**
     * Indique si le mot est déjà en majuscules.
     *
     * @return {@code true} si la mise en majuscules ne change pas le mot
     */
    public boolean normalized() {
        return word.equals(word.toUpperCase(Locale.ROOT));
    }

    /**
     * Renvoie la requête et ses variantes d'apostrophes sans doublon.
     *
     * @return liste contenant le mot saisi, puis ses variantes avec apostrophes courbes ou droites
     */
    public List<String> variants() {
        return List.copyOf(new LinkedHashSet<>(List.of(word, word.replace('\'', '’'), word.replace('’', '\''))));
    }
}
