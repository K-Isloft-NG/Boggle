package fr.univ_eiffel.jdict;

import fr.univ_eiffel.jdict.build.IndexBuilder;
import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryEntry;
import fr.univ_eiffel.jdict.store.BinaryIndexReader;
import fr.univ_eiffel.jdict.store.BinaryIndexWriter;
import fr.univ_eiffel.jdict.store.DefinitionFileWriter;
import fr.univ_eiffel.jdict.store.DictionaryLocation;
import fr.univ_eiffel.jdict.store.EntryRange;
import fr.univ_eiffel.jdict.store.JsonEntrySerializer;
import fr.univ_eiffel.jdict.store.ZlibCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InteractiveUITest {
    private static final String WELCOME = "Dictionnaire ouvert. Tapez un mot, :help pour l'aide, :quit pour quitter.\n";

    @Test
    void returnsExactJsonAndQuits(@TempDir Path directory) throws IOException {
        Result result = run("congres\n:quit\n", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, DictionaryLookupTest.jsonLine("congres") + "\n");
        assertEquals(WELCOME + "> > Au revoir\n", result.diagnostic());
    }

    @Test
    void returnsNormalizedMatchesAndStopsAtEndOfInput(@TempDir Path directory) throws IOException {
        Result result = run("CONGRES\n", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, String.join("\n", DictionaryLookupTest.jsonLine("Congr\u00e8s"),
                DictionaryLookupTest.jsonLine("congres"), DictionaryLookupTest.jsonLine("congr\u00e8s")) + "\n");
        assertTrue(result.diagnostic().endsWith("Au revoir\n"));
    }

    @Test
    void readsAndWritesAccentsInYaml(@TempDir Path directory) throws IOException {
        Result result = run("yaml:congr\u00e8s\n:quit\n", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, """
                ---
                title: "congr\u00e8s"
                definitions:
                  "nom":
                    - "D\u00e9finition de congr\u00e8s."
                """);
    }

    @Test
    void matchesTheOneShotSearcherByteForByte(@TempDir Path directory) throws IOException {
        String base = plainDictionary(directory);
        for (String query : List.of("congres", "CONGRES", "yaml:CONGRES", "presqu'\u00eele")) {
            ByteArrayOutputStream expected = new ByteArrayOutputStream();
            try (PrintStream err = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8)) {
                assertEquals(0, DictionarySearcher.run(new String[]{base, query}, expected, err));
            }
            Result result = run(query + "\n:quit\n", base);
            assertEquals(0, result.code());
            assertArrayEquals(expected.toByteArray(), result.output(), query);
        }
    }

    @Test
    void keepsServingQueriesAfterAMissingWord(@TempDir Path directory) throws IOException {
        Result result = run("plage\nzebre\nCONGRES\n:quit\n", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, String.join("\n", DictionaryLookupTest.jsonLine("plage"),
                DictionaryLookupTest.jsonLine("Congr\u00e8s"), DictionaryLookupTest.jsonLine("congres"),
                DictionaryLookupTest.jsonLine("congr\u00e8s")) + "\n");
        assertEquals(WELCOME + "> > Aucune entree trouvee\n> > Au revoir\n", result.diagnostic());
    }

    @Test
    void showsHelpAndHandlesUnknownAndEmptyCommands(@TempDir Path directory) throws IOException {
        Result result = run(":help\n:aide\n\n   \nyaml:\n:quit\n", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, """
                Commandes :
                  mot          definitions du mot exact (JSON)
                  MOT          toutes les formes de ce mot normalise (JSON)
                  yaml:mot     meme recherche, resultat en YAML
                  :help        affiche cette aide
                  :quit        quitte (ou fin de l'entree)
                """);
        assertEquals(WELCOME + "> > Commande inconnue : :aide. Tapez :help.\n> > > Requete vide\n> Au revoir\n",
                result.diagnostic());
    }

    @Test
    void acceptsWindowsLineEndings(@TempDir Path directory) throws IOException {
        Result result = run("congres\r\n:quit\r\n", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, DictionaryLookupTest.jsonLine("congres") + "\n");
    }

    @Test
    void searchesCompressedFilesWithOrWithoutPrefix(@TempDir Path directory) throws IOException {
        String plain = plainDictionary(directory.resolve("plain"));
        String compressed = compressedDictionary(directory.resolve("compressed")).base().toString();
        for (String input : List.of("CONGRES\n", "yaml:congr\u00e8s\n:quit\n")) {
            Result reference = run(input, plain);
            assertEquals(0, reference.code());
            for (String base : List.of(compressed, "compressed:" + compressed)) {
                Result result = run(input, base);
                assertEquals(0, result.code());
                assertArrayEquals(reference.output(), result.output());
            }
        }
    }

    @Test
    void reportsUsageAndOpeningErrors(@TempDir Path directory) throws IOException {
        String base = plainDictionary(directory);
        assertError(run(""), 2, "Usage : InteractiveUI [--machine] <chemin sans extension>");
        assertError(run("", base, "autre"), 2, "Usage : InteractiveUI [--machine] <chemin sans extension>");
        assertError(run("", "compressed:"), 2, "Chemin invalide");

        Files.delete(directory.resolve("definitions.index"));
        assertError(run("", base), 1, "Erreur : ");
    }

    @Test
    void keepsServingQueriesAfterCorruptedEntry(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedDictionary(directory);
        EntryRange range;
        try (BinaryIndexReader index = new BinaryIndexReader(location.indexFile())) {
            range = index.range(0);
        }
        byte[] file = Files.readAllBytes(location.dictFile());
        file[range.start() + range.length() / 2] ^= 0x40;
        Files.write(location.dictFile(), file);

        Result result = run("aujourd'hui\nplage\n:quit\n", location.base().toString());
        assertEquals(0, result.code());
        assertOutput(result, DictionaryLookupTest.jsonLine("plage") + "\n");
        assertEquals(WELCOME + "> Erreur : Entree zlib invalide a l'octet " + range.start() + ".\n> > Au revoir\n",
                result.diagnostic());
    }

    @Test
    void framesExactAndNormalizedResponses(@TempDir Path directory) throws IOException {
        String base = plainDictionary(directory);
        Result exact = run("congres\n:quit\n", "--machine", base);
        assertEquals(0, exact.code());
        assertOutput(exact, DictionaryLookupTest.jsonLine("congres") + "\n\n");
        assertEquals("", exact.diagnostic());
        Result normalized = run("CONGRES\n", "--machine", base);
        assertEquals(0, normalized.code());
        assertOutput(normalized, String.join("\n", DictionaryLookupTest.jsonLine("Congr\u00e8s"),
                DictionaryLookupTest.jsonLine("congres"), DictionaryLookupTest.jsonLine("congr\u00e8s")) + "\n\n");
        assertEquals("", normalized.diagnostic());
    }

    @Test
    void framesMissingResultsAndKeepsServing(@TempDir Path directory) throws IOException {
        Result result = run("zebre\nplage\n", "--machine", plainDictionary(directory));
        assertEquals(0, result.code());
        assertOutput(result, "\n" + DictionaryLookupTest.jsonLine("plage") + "\n\n");
        assertEquals("Aucune entree trouvee\n", result.diagnostic());
    }

    @Test
    void framesYamlWithoutChangingItsContents(@TempDir Path directory) throws IOException {
        String base = plainDictionary(directory);
        Result normal = run("yaml:plage\n", base);
        Result machine = run("yaml:plage\n", "--machine", base);
        byte[] expected = (new String(normal.output(), StandardCharsets.UTF_8) + "\n").getBytes(StandardCharsets.UTF_8);
        assertEquals(0, machine.code());
        assertArrayEquals(expected, machine.output());
        assertEquals("", machine.diagnostic());
    }

    @Test
    void framesHelpAndErrorsButIgnoresBlankInput(@TempDir Path directory) throws IOException {
        String input = ":help\n:aide\nyaml:\n\n   \n:quit\n";
        String base = plainDictionary(directory);
        Result normal = run(input, base);
        Result machine = run(input, "--machine", base);
        assertEquals(0, machine.code());
        assertOutput(machine, new String(normal.output(), StandardCharsets.UTF_8) + "\n\n\n");
        assertEquals("Commande inconnue : :aide. Tapez :help.\nRequete vide\n", machine.diagnostic());
    }

    @Test
    void reportsCorruptEntryAndFramesFollowingResult(@TempDir Path directory) throws IOException {
        DictionaryLocation location = compressedDictionary(directory);
        EntryRange range;
        try (BinaryIndexReader index = new BinaryIndexReader(location.indexFile())) {
            range = index.range(0);
        }
        byte[] bytes = Files.readAllBytes(location.dictFile());
        bytes[range.start() + range.length() / 2] ^= 0x40;
        Files.write(location.dictFile(), bytes);
        Result result = run("aujourd'hui\nplage\n:quit\n", "--machine", location.base().toString());
        assertEquals(0, result.code());
        assertOutput(result, "\n" + DictionaryLookupTest.jsonLine("plage") + "\n\n");
        assertTrue(result.diagnostic().startsWith("Erreur : "));
    }

    @Test
    void rejectsUnsupportedMachineArguments(@TempDir Path directory) throws IOException {
        String base = plainDictionary(directory);
        String usage = "Usage : InteractiveUI [--machine] <chemin sans extension>";
        assertError(run("", "--machine"), 2, usage);
        assertError(run("", base, "--machine"), 2, usage);
        assertError(run("", "--autre", base), 2, usage);
        assertError(run("", "--machine", base, "autre"), 2, usage);
        assertError(run("", "--machine", "compressed:"), 2, "Chemin invalide");
    }

    private static String plainDictionary(Path directory) throws IOException {
        return DictionaryLookupTest.writeDictionary(directory, DictionaryLookupTest.SMALL_TITLES).toString();
    }

    private static DictionaryLocation compressedDictionary(Path directory) throws IOException {
        DictionaryLocation location = new DictionaryLocation(directory.resolve("definitions"), true);
        DefinitionFileHeader header = DefinitionFileHeader.forLanguage("fr", Instant.EPOCH, "zlib");
        IndexBuilder index = new IndexBuilder();
        try (DefinitionFileWriter writer = new DefinitionFileWriter(location.dictFile(), header,
                new JsonEntrySerializer(), new ZlibCodec())) {
            for (String title : DictionaryLookupTest.SMALL_TITLES) {
                index.add(writer.write(new DictionaryEntry(title, Map.of("nom", List.of("D\u00e9finition de " + title + ".")))));
            }
        }
        new BinaryIndexWriter().write(location.indexFile(), index.sortedEntries());
        return location;
    }

    private static Result run(String input, String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream diagnostics = new ByteArrayOutputStream();
        ByteArrayInputStream in = new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8));
        try (PrintStream err = new PrintStream(diagnostics, true, StandardCharsets.UTF_8)) {
            int code = InteractiveUI.run(args, in, out, err);
            return new Result(code, out.toByteArray(), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    private static void assertOutput(Result result, String expected) {
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), result.output());
    }

    private static void assertError(Result result, int code, String message) {
        assertEquals(code, result.code());
        assertEquals(0, result.output().length);
        assertTrue(result.diagnostic().startsWith(message), result.diagnostic());
        assertTrue(StandardCharsets.US_ASCII.newEncoder().canEncode(result.diagnostic()));
    }

    private record Result(int code, byte[] output, String diagnostic) {
    }
}
