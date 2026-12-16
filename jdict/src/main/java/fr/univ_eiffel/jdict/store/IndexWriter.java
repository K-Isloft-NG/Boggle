package fr.univ_eiffel.jdict.store;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Écrit un index à partir d'entrées déjà triées. */
public interface IndexWriter {
    /**
     * Écrit les positions des entrées dans leur ordre de tri.
     *
     * @param file chemin de l'index à écrire
     * @param sortedEntries entrées dans l'ordre de l'index
     * @throws IOException si la création ou l'écriture échoue
     */
    void write(Path file, List<IndexEntry> sortedEntries) throws IOException;
}
