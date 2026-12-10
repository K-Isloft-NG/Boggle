package fr.univ_eiffel.jdict.store;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DictionaryLocationTest {
    @Test
    void parsesPlainAndCompressedPaths() {
        DictionaryLocation plain = DictionaryLocation.parse("definitions");
        assertEquals(Path.of("definitions"), plain.base());
        assertFalse(plain.compressedRequested());

        DictionaryLocation compressed = DictionaryLocation.parse("compressed:definitions");
        assertEquals(Path.of("definitions"), compressed.base());
        assertTrue(compressed.compressedRequested());
        assertTrue(compressed.dictFile().endsWith("definitions.dict"));
        assertTrue(compressed.indexFile().endsWith("definitions.index"));

        Path nested = Path.of("dir", "x");
        assertEquals(nested, DictionaryLocation.parse("compressed:" + nested).base());
    }

    @Test
    void doesNotActivateCompressionForAnUppercasePrefix() {
        try {
            assertFalse(DictionaryLocation.parse("Compressed:x").compressedRequested());
        } catch (IllegalArgumentException accepted) {
            // Le système de fichiers peut refuser le deux-points dans le nom.
        }
    }

    @Test
    void rejectsMissingBasePaths() {
        assertThrows(IllegalArgumentException.class, () -> DictionaryLocation.parse(""));
        assertThrows(IllegalArgumentException.class, () -> DictionaryLocation.parse("compressed:"));
    }
}
