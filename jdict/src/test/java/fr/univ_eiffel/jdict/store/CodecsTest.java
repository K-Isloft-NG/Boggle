package fr.univ_eiffel.jdict.store;

import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CodecsTest {
    @Test
    void mapsTheTwoCompressionNames() throws DictionaryFormatException {
        assertEquals("none", DefinitionFileHeader.COMPRESSION_NONE);
        assertEquals("zlib", DefinitionFileHeader.COMPRESSION_ZLIB);
        assertInstanceOf(PlainCodec.class, Codecs.forName("none"));
        assertInstanceOf(ZlibCodec.class, Codecs.forName("zlib"));
    }

    @Test
    void reportsUnknownCompressionInAscii() {
        DictionaryFormatException error = assertThrows(DictionaryFormatException.class, () -> Codecs.forName("lz4"));
        assertTrue(error.getMessage().contains("lz4"));
        assertTrue(StandardCharsets.US_ASCII.newEncoder().canEncode(error.getMessage()));
    }
}
