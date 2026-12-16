package fr.univ_eiffel.jdict.store;

import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryEntry;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import fr.univ_eiffel.jdict.text.ConsoleMessages;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONParserConfiguration;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Lit les définitions dans l'ordre d'écriture du dictionnaire. */
public final class DefinitionFileReader implements Closeable {
    private static final JSONParserConfiguration STRICT_JSON = new JSONParserConfiguration().withStrictMode();
    private final BufferedReader input;
    private final DefinitionFileHeader header;
    private final Path file;
    private boolean started;

    /**
     * Lit l'en-tête et prépare la lecture du fichier de définitions.
     *
     * @param file chemin du fichier de définitions
     * @throws DictionaryFormatException si l'en-tête est invalide
     * @throws IOException si le fichier ne peut pas être ouvert ou lu
     */
    public DefinitionFileReader(Path file) throws IOException {
        this.file = file;
        header = DefinitionHeaderReader.read(file);
        input = header.compressed() ? null : Files.newBufferedReader(file, StandardCharsets.UTF_8);
        try {
            if (input != null) {
                input.readLine();
            }
        } catch (IOException error) {
            try {
                input.close();
            } catch (IOException closeError) {
                error.addSuppressed(closeError);
            }
            throw error;
        }
    }

    /**
     * Renvoie l'en-tête du fichier.
     *
     * @return métadonnées lues à l'ouverture
     */
    public DefinitionFileHeader header() {
        return header;
    }

    /**
     * Transmet chaque entrée une seule fois et renvoie leur nombre.
     *
     * @param consumer traitement appelé pour chaque entrée dans l'ordre du fichier de définitions
     * @return nombre d'entrées transmises
     * @throws IllegalStateException si un parcours a déjà été lancé
     * @throws DictionaryFormatException si une entrée est invalide ou si l'index requis manque
     * @throws IOException si la lecture échoue
     */
    public long forEachEntry(Consumer<DictionaryEntry> consumer) throws IOException {
        Objects.requireNonNull(consumer);
        if (started) {
            throw new IllegalStateException("Les entrees ont deja ete lues.");
        }
        started = true;
        if (header.compressed()) {
            return readCompressedEntries(consumer);
        }
        return readPlainEntries(consumer);
    }

    private long readPlainEntries(Consumer<DictionaryEntry> consumer) throws IOException {
        long lineNumber = 1;
        String line;
        while ((line = input.readLine()) != null) {
            lineNumber++;
            DictionaryEntry entry;
            try {
                entry = parseEntry(line);
            } catch (JSONException | IllegalArgumentException error) {
                throw new DictionaryFormatException("Entree invalide a la ligne " + lineNumber + " : "
                        + ConsoleMessages.ascii(file.toString()), error);
            }
            consumer.accept(entry);
        }
        return lineNumber - 1;
    }

    /**
     * Ferme le fichier de définitions.
     *
     * @throws IOException si la fermeture échoue
     */
    @Override
    public void close() throws IOException {
        if (input != null) {
            input.close();
        }
    }

    private long readCompressedEntries(Consumer<DictionaryEntry> consumer) throws IOException {
        Path indexFile = compressedIndex();
        EntryCodec codec = Codecs.forName(header.compression());
        try (IndexReader index = new BinaryIndexReader(indexFile);
                RandomEntryReader entries = new RandomEntryReader(file, codec)) {
            List<EntryRange> ranges = new ArrayList<>(index.size());
            for (int i = 0; i < index.size(); i++) {
                ranges.add(index.range(i));
            }
            ranges.sort(Comparator.comparingInt(EntryRange::start));
            for (EntryRange range : ranges) {
                consumer.accept(readCompressedEntry(entries, range));
            }
            return ranges.size();
        }
    }

    private Path compressedIndex() throws DictionaryFormatException {
        String path = file.toString();
        if (!path.endsWith(".dict")) {
            throw new DictionaryFormatException("Index introuvable : " + ConsoleMessages.ascii(path));
        }
        Path indexFile = Path.of(path.substring(0, path.length() - ".dict".length()) + ".index");
        if (Files.notExists(indexFile)) {
            throw new DictionaryFormatException("Index introuvable : " + ConsoleMessages.ascii(indexFile.toString()));
        }
        return indexFile;
    }

    private DictionaryEntry readCompressedEntry(RandomEntryReader entries, EntryRange range) throws IOException {
        try {
            return parseEntry(entries.read(range));
        } catch (IllegalStateException error) {
            throw new DictionaryFormatException("Entree zlib invalide a l'octet " + range.start() + ".", error);
        } catch (DictionaryFormatException | JSONException | IllegalArgumentException error) {
            throw new DictionaryFormatException("Entree invalide a l'octet " + range.start() + " : "
                    + ConsoleMessages.ascii(file.toString()), error);
        }
    }

    private static DictionaryEntry parseEntry(String line) {
        JSONObject fields = new JSONObject(line, STRICT_JSON);
        String title = fields.getString("title");
        JSONObject types = fields.getJSONObject("definitions");

        Map<String, List<String>> definitions = new LinkedHashMap<>();
        for (String type : types.keySet()) {
            JSONArray values = types.getJSONArray(type);
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < values.length(); i++) {
                texts.add(values.getString(i));
            }
            definitions.put(type, texts);
        }
        return new DictionaryEntry(title, definitions);
    }
}
