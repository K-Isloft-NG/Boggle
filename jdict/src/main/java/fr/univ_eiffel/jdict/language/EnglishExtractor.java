package fr.univ_eiffel.jdict.language;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reconnaît la section anglaise et ses parties du discours. */
public final class EnglishExtractor extends AbstractWiktionaryExtractor {
    private static final Pattern LANGUAGE = Pattern.compile("==\\s*English\\s*==");
    private static final Pattern HEADING = Pattern.compile("^(={3,6})\\s*([^=]+?)\\s*\\1\\s*$");
    private static final Pattern NUMBER = Pattern.compile(" [0-9]+$");
    private static final Set<String> TYPES = Set.of(
            "Adjective", "Adverb", "Ambiposition", "Article", "Circumposition", "Classifier",
            "Conjunction", "Contraction", "Counter", "Determiner", "Ideophone", "Interjection",
            "Noun", "Numeral", "Participle", "Particle", "Postposition", "Preposition", "Pronoun",
            "Proper noun", "Verb", "Circumfix", "Combining form", "Infix", "Interfix", "Prefix",
            "Root", "Suffix", "Diacritical mark", "Letter", "Ligature", "Number", "Punctuation mark",
            "Syllable", "Symbol", "Phrase", "Proverb", "Prepositional phrase", "Abbreviation",
            "Acronym", "Initialism");

    /** Renvoie le code de la langue anglaise. */
    @Override
    public String languageCode() {
        return "en";
    }

    @Override
    protected boolean isLanguageHeading(String line) {
        return LANGUAGE.matcher(line.strip()).matches();
    }

    @Override
    protected Optional<String> wordTypeOf(String headingLine) {
        Matcher match = HEADING.matcher(headingLine);
        if (!match.matches()) {
            return Optional.empty();
        }
        String title = NUMBER.matcher(match.group(2).strip()).replaceFirst("");
        if (!TYPES.contains(title)) {
            return Optional.empty();
        }
        return Optional.of(title.toLowerCase(Locale.ROOT));
    }
}
