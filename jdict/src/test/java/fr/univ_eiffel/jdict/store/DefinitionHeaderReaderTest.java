package fr.univ_eiffel.jdict.store;

import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryEntry;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DefinitionHeaderReaderTest {
    private static final DefinitionFileHeader PLAIN = new DefinitionFileHeader("definition file", "20261116T083000Z", "fr");

    @Test
    void readsPlainAndCompressedHeaders(@TempDir Path directory) throws IOException {
        Path plain = directory.resolve("plain.dict");
        Files.writeString(plain, new JsonEntrySerializer().serializeHeader(PLAIN) + "\n", StandardCharsets.UTF_8);
        assertEquals(PLAIN, DefinitionHeaderReader.read(plain));

        Path compressed = directory.resolve("compressed.dict");
        DefinitionFileHeader header = new DefinitionFileHeader("definition file", "20261116T083000Z", "fr", "zlib");
        IndexEntry range;
        try (DefinitionFileWriter writer = new DefinitionFileWriter(compressed, header,
                new JsonEntrySerializer(), new ZlibCodec())) {
            range = writer.write(new DictionaryEntry("plage", Map.of("nom", List.of("Texte 0"))));
        }

        byte[] file = Files.readAllBytes(compressed);
        boolean containsLf = false;
        for (int i = range.start(); i <= range.end(); i++) {
            containsLf |= file[i] == '\n';
        }
        assertTrue(containsLf);
        assertThrows(CharacterCodingException.class, () -> StandardCharsets.UTF_8.newDecoder()
                .decode(ByteBuffer.wrap(file, range.start(), range.end() - range.start() + 1)));
        assertEquals(header, DefinitionHeaderReader.read(compressed));
    }

    @Test
    void rejectsMalformedMissingOversizedAndUnterminatedHeaders(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("essai.dict");
        for (String invalid : List.of("", "invalide\n", "{\"description\":\"definition file\",\"created_on\":\"date\"}\n",
                "x".repeat(5000), new JsonEntrySerializer().serializeHeader(PLAIN))) {
            Files.writeString(file, invalid, StandardCharsets.UTF_8);
            DictionaryFormatException error = assertThrows(DictionaryFormatException.class, () -> DefinitionHeaderReader.read(file));
            assertTrue(error.getMessage().contains("essai.dict"));
            assertTrue(StandardCharsets.US_ASCII.newEncoder().canEncode(error.getMessage()));
        }
    }
}
