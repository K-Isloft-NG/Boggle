package fr.univ_eiffel.jdict.search;

import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import fr.univ_eiffel.jdict.store.BinaryIndexReader;
import fr.univ_eiffel.jdict.store.Codecs;
import fr.univ_eiffel.jdict.store.DefinitionHeaderReader;
import fr.univ_eiffel.jdict.store.DictionaryLocation;
import fr.univ_eiffel.jdict.store.EntryRange;
import fr.univ_eiffel.jdict.store.IndexOrder;
import fr.univ_eiffel.jdict.store.IndexReader;
import fr.univ_eiffel.jdict.store.RandomEntryReader;
import fr.univ_eiffel.jdict.text.TextNormalizer;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Recherche des définitions par dichotomie dans l'index du dictionnaire. */
public final class DictionaryLookup implements Closeable {
    private final IndexReader index;
    private final RandomEntryReader entries;

    /**
     * Associe l'index à son lecteur de définitions.
     *
     * @param index lecteur des positions triées
     * @param entries lecteur des entrées référencées par les positions
     */
    public DictionaryLookup(IndexReader index, RandomEntryReader entries) {
        this.index = index;
        this.entries = entries;
    }

    /**
     * Ouvre l'index et choisit le codec à partir de l'en-tête des définitions.
     *
     * @param base chemin du dictionnaire sans extension
     * @return dictionnaire ouvert à fermer après la recherche
     * @throws DictionaryFormatException si l'index, l'en-tête ou le codec est invalide
     * @throws IOException si l'un des fichiers ne peut pas être ouvert ou lu
     */
    public static DictionaryLookup open(Path base) throws IOException {
        DictionaryLocation location = new DictionaryLocation(base, false);
        IndexReader index = new BinaryIndexReader(location.indexFile());
        try {
            Path file = location.dictFile();
            DefinitionFileHeader header = DefinitionHeaderReader.read(file);
            return new DictionaryLookup(index, new RandomEntryReader(file, Codecs.forName(header.compression())));
        } catch (IOException | RuntimeException error) {
            try {
                index.close();
            } catch (IOException closeError) {
                error.addSuppressed(closeError);
            }
            throw error;
        }
    }

    /**
     * Renvoie les lignes JSON trouvées, dans l'ordre de l'index.
     *
     * @param query requête exacte ou normalisée
     * @return lignes JSON sans leur séparateur, ou liste vide en l'absence de résultat
     * @throws DictionaryFormatException si une entrée ou sa position est invalide
     * @throws IOException si la lecture échoue
     */
    public List<String> find(SearchQuery query) throws IOException {
        TreeSet<Integer> positions = new TreeSet<>();
        boolean normalized = query.normalized();
        for (String variant : query.variants()) {
            String key = TextNormalizer.normalize(variant);
            int first = lowerBound(key, variant, normalized);
            if (normalized) {
                for (int position = first; position < index.size(); position++) {
                    if (!TextNormalizer.normalize(titleAt(position)).equals(key)) {
                        break;
                    }
                    positions.add(position);
                }
            } else if (first < index.size() && titleAt(first).equals(variant)) {
                positions.add(first);
            }
        }
        List<String> results = new ArrayList<>(positions.size());
        for (int position : positions) {
            EntryRange range = index.range(position);
            try {
                results.add(entries.read(range));
            } catch (IllegalStateException error) {
                throw invalidCompressedEntry(range, error);
            }
        }
        return results;
    }

    private int lowerBound(String key, String title, boolean normalized) throws IOException {
        int low = 0;
        int high = index.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            String currentTitle = titleAt(middle);
            String currentKey = TextNormalizer.normalize(currentTitle);
            int comparison = normalized ? currentKey.compareTo(key)
                    : IndexOrder.compare(currentKey, currentTitle, key, title);
            if (comparison < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private String titleAt(int position) throws IOException {
        EntryRange range = index.range(position);
        try {
            return entries.readTitle(range);
        } catch (IllegalStateException error) {
            throw invalidCompressedEntry(range, error);
        }
    }

    private static DictionaryFormatException invalidCompressedEntry(EntryRange range, IllegalStateException error) {
        return new DictionaryFormatException("Entree zlib invalide a l'octet " + range.start() + ".", error);
    }

    /**
     * Ferme le lecteur de définitions et le lecteur d'index.
     *
     * @throws IOException si la fermeture d'un des lecteurs échoue
     */
    @Override
    public void close() throws IOException {
        try (index) {
            entries.close();
        }
    }
}
