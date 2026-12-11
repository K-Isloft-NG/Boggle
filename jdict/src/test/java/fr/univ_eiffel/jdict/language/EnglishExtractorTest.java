package fr.univ_eiffel.jdict.language;

import fr.univ_eiffel.jdict.model.DictionaryEntry;
import fr.univ_eiffel.jdict.model.WikiPage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EnglishExtractorTest {
    private final EnglishExtractor extractor = new EnglishExtractor();
    private static final String FREE = """
            ==English==
            ===Pronunciation===
            ===Etymology 1===
            ====Adjective====
            # Not imprisoned.
            # Unrestricted.
            #* An example.
            #: A note.
            =====Translations=====
            # Trap.
            ====Adverb====
            # Without charge.
            ===Etymology 2===
            ====Verb====
            # To release.
            ## A subsense.
            # To liberate.
            """;

    @Test
    void recognizesOnlyTheEnglishLanguageHeading() {
        for (String line : List.of("==English==", "== English ==")) {
            assertTrue(extractor.isLanguageHeading(line));
        }
        for (String line : List.of("==French==", "==Translingual==", "==Old English==", "===English===")) {
            assertFalse(extractor.isLanguageHeading(line));
        }
        assertEquals("en", extractor.languageCode());
    }

    @Test
    void acceptsWordTypesAndNumberedHeadings() {
        assertEquals("noun", extractor.wordTypeOf("===Noun===").orElseThrow());
        assertEquals("proper noun", extractor.wordTypeOf("====Proper noun====").orElseThrow());
        assertEquals("verb", extractor.wordTypeOf("=====Verb=====").orElseThrow());
        assertEquals("interjection", extractor.wordTypeOf("=== Interjection ===").orElseThrow());
        assertEquals("noun", extractor.wordTypeOf("===Noun 2===").orElseThrow());
    }

    @Test
    void rejectsNonTypesAndMalformedHeadings() {
        for (String heading : List.of("===Etymology 1===", "===Pronunciation===", "====Translations====",
                "===noun===", "===Nouns===", "==Noun==", "===Noun====")) {
            assertTrue(extractor.wordTypeOf(heading).isEmpty(), heading);
        }
    }

    @Test
    void extractsTypesAndSkipsExamplesAndOtherSections() {
        DictionaryEntry entry = extractor.extract(new WikiPage("free", FREE)).orElseThrow();
        assertEquals(List.of("adjective", "adverb", "verb"), new ArrayList<>(entry.definitions().keySet()));
        assertEquals(Map.of("adjective", List.of("Not imprisoned.", "Unrestricted."),
                "adverb", List.of("Without charge."), "verb", List.of("To release.", "To liberate.")), entry.definitions());
    }

    @Test
    void ignoresPagesWithoutEnglishDefinitions() {
        for (String text : List.of("==French==\n===Noun===\n# cat", "==English==\n===Etymology===\n===Translations===\n# trap",
                "#REDIRECT [[free]]")) {
            assertTrue(extractor.extract(new WikiPage("word", text)).isEmpty());
        }
    }

    @Test
    void ignoresDefinitionsFromOtherLanguages() {
        String text = "==Translingual==\n===Symbol===\n# symbol\n==English==\n===Article===\n# one\n===Letter===\n# a";
        DictionaryEntry entry = extractor.extract(new WikiPage("a", text)).orElseThrow();
        assertEquals(Map.of("article", List.of("one"), "letter", List.of("a")), entry.definitions());
    }

    @Test
    void treatsLfAndCrLfEqually() {
        assertEquals(extractor.extract(new WikiPage("free", FREE)),
                extractor.extract(new WikiPage("free", FREE.replace("\n", "\r\n"))));
    }

    @Test
    void selectsRegisteredLanguagesAndListsThemInStableOrder() {
        assertInstanceOf(EnglishExtractor.class, LanguageExtractors.forCode("en"));
        assertInstanceOf(FrenchExtractor.class, LanguageExtractors.forCode("fr"));
        assertEquals(Set.of("en", "fr"), LanguageExtractors.supportedCodes());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> LanguageExtractors.forCode("de"))
                .getMessage().contains("en, fr"));
    }
}
