package fr.univ_eiffel.jdict.language;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reconnaît la section française et ses types de mots. */
public final class FrenchExtractor extends AbstractWiktionaryExtractor {
    private static final Pattern LANGUAGE = Pattern.compile("==\\s*\\{\\{langue\\|fr\\}\\}\\s*==");
    private static final Pattern WORD_TYPE = Pattern.compile("^={3,}\\s*\\{\\{S\\|([^|}]+)\\|fr(\\||\\}\\})");

    /** Crée un extracteur pour le Wiktionnaire français. */
    public FrenchExtractor() {
    }

    /**
     * Donne le code de la langue française.
     *
     * @return code {@code fr}
     */
    @Override
    public String languageCode() {
        return "fr";
    }

    /**
     * Reconnaît l'en-tête de la section française.
     *
     * @param line ligne de titre à examiner
     * @return {@code true} si le titre contient le modèle de langue du français
     */
    @Override
    protected boolean isLanguageHeading(String line) {
        return LANGUAGE.matcher(line.strip()).matches();
    }

    /**
     * Lit le type de mot dans un titre qui utilise le modèle de section français.
     *
     * @param headingLine ligne de titre à examiner
     * @return type indiqué dans le modèle, ou résultat vide si le titre n'est pas reconnu
     */
    @Override
    protected Optional<String> wordTypeOf(String headingLine) {
        Matcher match = WORD_TYPE.matcher(headingLine);
        if (match.find()) {
            String type = match.group(1).strip();
            if (!type.isEmpty()) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
