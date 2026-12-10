package fr.univ_eiffel.jdict;

import fr.univ_eiffel.jdict.build.IndexBuilder;
import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryEntry;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import fr.univ_eiffel.jdict.search.DictionaryLookup;
import fr.univ_eiffel.jdict.search.SearchQuery;
import fr.univ_eiffel.jdict.store.BinaryIndexWriter;
import fr.univ_eiffel.jdict.store.DefinitionFileReader;
import fr.univ_eiffel.jdict.store.DefinitionFileWriter;
import fr.univ_eiffel.jdict.store.DefinitionHeaderReader;
import fr.univ_eiffel.jdict.store.DictionaryLocation;
import fr.univ_eiffel.jdict.store.EntryRange;
import fr.univ_eiffel.jdict.store.IndexEntry;
import fr.univ_eiffel.jdict.store.JsonEntrySerializer;
import fr.univ_eiffel.jdict.store.RandomEntryReader;
import fr.univ_eiffel.jdict.store.ZlibCodec;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CompressedDictionaryTest {
    private static final Clock CLOCK = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);

    @Test
    void storesContiguousRangesAndReadsEachEntryExactly(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedLocation(directory);
        List<IndexEntry> entries = writeSmallCompressedDictionary(location);
        DefinitionFileHeader header = DefinitionFileHeader.forLanguage("fr", Instant.EPOCH, "zlib");
        int headerLength = (new JsonEntrySerializer().serializeHeader(header) + "\n")
                .getBytes(StandardCharsets.UTF_8).length;

        int next = headerLength;
        try (RandomEntryReader reader = new RandomEntryReader(location.dictFile(), new ZlibCodec())) {
            for (IndexEntry entry : entries) {
                EntryRange range = new EntryRange(entry.start(), entry.end());
                assertEquals(next, range.start());
                assertEquals(DictionaryLookupTest.jsonLine(entry.title()), reader.read(range));
                assertEquals(entry.title(), reader.readTitle(range));
                next += range.length();
            }
        }
        assertEquals(next, Files.size(location.dictFile()));
    }

    @Test
    void looksUpTheSameEntriesWithBothCodecs(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedLocation(directory);
        writeSmallCompressedDictionary(location);
        Path plain = DictionaryLookupTest.writeDictionary(directory, DictionaryLookupTest.SMALL_TITLES);
        try (DictionaryLookup compressed = DictionaryLookup.open(location.base());
                DictionaryLookup uncompressed = DictionaryLookup.open(plain)) {
            assertResults(compressed, uncompressed, "congres", List.of("congres"));
            assertResults(compressed, uncompressed, "CONGRES", List.of("Congr\u00e8s", "congres", "congr\u00e8s"));
            assertResults(compressed, uncompressed, "presqu'\u00eele", List.of("presqu\u2019\u00eele"));
            assertResults(compressed, uncompressed, "zebre", List.of());
        }
    }

    @Test
    void readsCompressedEntriesInFileOrderOnlyOnce(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedLocation(directory);
        writeSmallCompressedDictionary(location);
        try (DefinitionFileReader reader = new DefinitionFileReader(location.dictFile())) {
            assertEquals("zlib", reader.header().compression());
            List<String> titles = new ArrayList<>();
            assertEquals(6, reader.forEachEntry(entry -> titles.add(entry.title())));
            assertEquals(DictionaryLookupTest.SMALL_TITLES, titles);
            assertThrows(IllegalStateException.class, () -> reader.forEachEntry(entry -> { }));
        }
        Files.delete(location.indexFile());
        try (DefinitionFileReader reader = new DefinitionFileReader(location.dictFile())) {
            DictionaryFormatException error = assertThrows(DictionaryFormatException.class,
                    () -> reader.forEachEntry(entry -> { }));
            assertTrue(error.getMessage().contains("Index introuvable"));
        }
    }

    @Test
    void reportsTheByteOffsetOfCorruptedZlib(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedLocation(directory);
        IndexEntry first = writeSmallCompressedDictionary(location).get(0);
        corruptEntry(location, first);
        try (DefinitionFileReader reader = new DefinitionFileReader(location.dictFile())) {
            DictionaryFormatException error = assertThrows(DictionaryFormatException.class,
                    () -> reader.forEachEntry(entry -> { }));
            assertEquals("Entree zlib invalide a l'octet " + first.start() + ".", error.getMessage());
        }
        try (DictionaryLookup reader = DictionaryLookup.open(location.base())) {
            DictionaryFormatException error = assertThrows(DictionaryFormatException.class,
                    () -> reader.find(SearchQuery.parse(first.title())));
            assertEquals("Entree zlib invalide a l'octet " + first.start() + ".", error.getMessage());
        }
    }

    @Test
    void buildsACompressedDictionaryFromTheMiniDump(@TempDir Path directory) throws IOException {
        DictionaryLocation plain = new DictionaryLocation(directory.resolve("definitions_p"), false);
        DictionaryLocation compressed = compressedLocation(directory);
        byte[] miniDump = compressedMiniDump();
        String normal = build(plain.base().toString(), miniDump);
        String zipped = build(DictionaryLocation.PREFIX + compressed.base(), miniDump);
        assertEquals("Termine : 11 pages lues, 7 entrees ecrites\nIndex ecrit : 7 entrees\n", normal);
        assertEquals(normal, zipped);
        assertEquals("zlib", DefinitionHeaderReader.read(compressed.dictFile()).compression());
        assertEquals("none", DefinitionHeaderReader.read(plain.dictFile()).compression());
        assertEquals(64, Files.size(compressed.indexFile()));
    }

    @Test
    void allowsThePrefixForSearchWithoutForcingCompression(@TempDir Path directory) throws IOException {
        Path plain = directory.resolve("definitions_p");
        Path compressed = compressedLocation(directory).base();
        byte[] miniDump = compressedMiniDump();
        build(plain.toString(), miniDump);
        build(DictionaryLocation.PREFIX + compressed, miniDump);

        for (String word : List.of("congres", "CONGRES", "yaml:CONGRES", "tour", "zebre")) {
            Result expected = run(DictionarySearcher::run, plain.toString(), word);
            assertEquals("zebre".equals(word) ? 3 : 0, expected.code());
            assertSameResult(expected, run(DictionarySearcher::run, compressed.toString(), word));
            assertSameResult(expected, run(DictionarySearcher::run, DictionaryLocation.PREFIX + compressed, word));
            assertSameResult(expected, run(DictionarySearcher::run, DictionaryLocation.PREFIX + plain, word));
        }
        assertError(2, "Chemin invalide", run(DictionarySearcher::run, "compressed:", "congres"));
    }

    @Test
    void exportsIdenticalBytesAndReadsSqlMetadataWithoutAnIndex(@TempDir Path directory) throws IOException {
        Path plain = directory.resolve("definitions_p");
        DictionaryLocation compressed = compressedLocation(directory);
        byte[] miniDump = compressedMiniDump();
        build(plain.toString(), miniDump);
        build(DictionaryLocation.PREFIX + compressed.base(), miniDump);

        Result words = assertExports(NormalizedExtractor::run, plain, compressed.base());
        assertExports(CharTableMaker::run, plain, compressed.base());
        Path wordsFile = Files.write(directory.resolve("words.txt"), words.output());
        Files.delete(compressed.indexFile());
        assertExports(SqlScriptMaker::run, plain, compressed.base(), wordsFile.toString(), "20261115", "Francais");
    }

    @Test
    void reportsUnknownCompressionCorruptedEntriesAndMissingExportIndex(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedLocation(directory);
        DefinitionFileHeader unknown = DefinitionFileHeader.forLanguage("fr", Instant.EPOCH, "lz4");
        Files.writeString(location.dictFile(), new JsonEntrySerializer().serializeHeader(unknown) + "\n", StandardCharsets.UTF_8);
        new BinaryIndexWriter().write(location.indexFile(), List.of());
        assertError(1, "Erreur : Compression inconnue : lz4", run(DictionarySearcher::run, location.base().toString(), "plage"));

        IndexEntry first = writeSmallCompressedDictionary(location).get(0);
        corruptEntry(location, first);
        assertError(1, "Erreur : Entree zlib invalide a l'octet " + first.start(),
                run(DictionarySearcher::run, location.base().toString(), first.title()));
        Files.delete(location.indexFile());
        assertError(1, "Erreur : Index introuvable", run(NormalizedExtractor::run, location.base().toString()));
    }

    private static Result assertExports(Command command, Path plain, Path compressed, String... extraArgs) {
        Result expected = run(command, arguments(plain.toString(), extraArgs));
        assertEquals(0, expected.code(), expected.diagnostic());
        assertSameResult(expected, run(command, arguments(compressed.toString(), extraArgs)));
        assertSameResult(expected, run(command, arguments(DictionaryLocation.PREFIX + compressed, extraArgs)));
        assertSameResult(expected, run(command, arguments(DictionaryLocation.PREFIX + plain, extraArgs)));
        return expected;
    }

    private static String[] arguments(String base, String[] extraArgs) {
        String[] result = new String[extraArgs.length + 1];
        result[0] = base;
        System.arraycopy(extraArgs, 0, result, 1, extraArgs.length);
        return result;
    }

    private static void assertSameResult(Result expected, Result actual) {
        assertEquals(expected.code(), actual.code(), actual.diagnostic());
        assertArrayEquals(expected.output(), actual.output());
        assertEquals(expected.diagnostic(), actual.diagnostic());
    }

    private static void assertError(int code, String message, Result actual) {
        assertEquals(code, actual.code());
        assertTrue(actual.diagnostic().startsWith(message), actual.diagnostic());
        assertTrue(StandardCharsets.US_ASCII.newEncoder().canEncode(actual.diagnostic()));
        assertEquals(0, actual.output().length);
    }

    private static String build(String argument, byte[] miniDump) {
        ByteArrayOutputStream diagnostics = new ByteArrayOutputStream();
        try (PrintStream err = new PrintStream(diagnostics, true, StandardCharsets.UTF_8)) {
            int code = DictionaryMaker.run(new String[]{"fr", argument}, new ByteArrayInputStream(miniDump), err, CLOCK);
            String text = diagnostics.toString(StandardCharsets.UTF_8);
            assertEquals(0, code, text);
            return text;
        }
    }

    private static byte[] compressedMiniDump() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream fixture = CompressedDictionaryTest.class.getClassLoader().getResourceAsStream("mini-dump-fr.xml");
                BZip2CompressorOutputStream compressed = new BZip2CompressorOutputStream(bytes)) {
            fixture.transferTo(compressed);
        }
        return bytes.toByteArray();
    }

    private static Result run(Command command, String... args) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ByteArrayOutputStream diagnostics = new ByteArrayOutputStream();
        try (PrintStream err = new PrintStream(diagnostics, true, StandardCharsets.UTF_8)) {
            int code = command.run(args, output, err);
            return new Result(code, output.toByteArray(), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    private interface Command {
        int run(String[] args, OutputStream out, PrintStream err);
    }

    private record Result(int code, byte[] output, String diagnostic) {
    }

    private static void assertResults(DictionaryLookup compressed, DictionaryLookup plain, String word, List<String> titles)
            throws IOException {
        List<String> expected = new ArrayList<>();
        for (String title : titles) {
            expected.add(DictionaryLookupTest.jsonLine(title));
        }
        SearchQuery query = SearchQuery.parse(word);
        assertEquals(expected, compressed.find(query));
        assertEquals(expected, plain.find(query));
    }

    private static DictionaryLocation compressedLocation(Path directory) {
        return new DictionaryLocation(directory.resolve("definitions_z"), true);
    }

    private static List<IndexEntry> writeSmallCompressedDictionary(DictionaryLocation location) throws IOException {
        DefinitionFileHeader header = DefinitionFileHeader.forLanguage("fr", Instant.EPOCH, "zlib");
        List<IndexEntry> entries = new ArrayList<>();
        IndexBuilder index = new IndexBuilder();
        try (DefinitionFileWriter writer = new DefinitionFileWriter(location.dictFile(), header,
                new JsonEntrySerializer(), new ZlibCodec())) {
            for (String title : DictionaryLookupTest.SMALL_TITLES) {
                IndexEntry entry = writer.write(new DictionaryEntry(title, Map.of("nom", List.of("D\u00e9finition de " + title + "."))));
                entries.add(entry);
                index.add(entry);
            }
        }
        new BinaryIndexWriter().write(location.indexFile(), index.sortedEntries());
        return entries;
    }

    private static void corruptEntry(DictionaryLocation location, IndexEntry entry) throws IOException {
        byte[] file = Files.readAllBytes(location.dictFile());
        int middle = entry.start() + (entry.end() - entry.start()) / 2;
        file[middle] ^= 0x40;
        Files.write(location.dictFile(), file);
    }
}
