package fr.univ_eiffel.jdict.build;

import fr.univ_eiffel.jdict.dump.DumpReader;
import fr.univ_eiffel.jdict.language.LanguageExtractor;
import fr.univ_eiffel.jdict.model.DictionaryEntry;
import fr.univ_eiffel.jdict.store.DefinitionFileWriter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.function.LongConsumer;

/** Enchaîne la lecture des pages, l'extraction et l'écriture des définitions. */
public final class DictionaryBuilder {
    private static final int PROGRESS_INTERVAL = 100_000;

    /** Crée un assembleur de dictionnaire. */
    public DictionaryBuilder() {
    }

    /**
     * Indique le nombre de pages lues et d'entrées écrites.
     *
     * @param pages nombre de pages de l'espace principal lues
     * @param entries nombre d'entrées écrites
     */
    public record BuildReport(long pages, long entries) {
    }

    /**
     * Construit le dictionnaire et signale la progression de la lecture.
     *
     * @param reader lecteur du dump, encore inutilisé
     * @param extractor extracteur de la langue choisie
     * @param writer fichier de définitions ouvert à l'écriture
     * @param index collecteur des positions écrites
     * @param progress traitement du compteur toutes les 100 000 pages
     * @return nombres de pages lues et d'entrées écrites
     * @throws IOException si la lecture du dump ou l'écriture des définitions échoue
     */
    public BuildReport build(DumpReader reader, LanguageExtractor extractor, DefinitionFileWriter writer,
            IndexBuilder index, LongConsumer progress) throws IOException {
        Counters counts = new Counters();
        try {
            reader.forEachPage(page -> {
                counts.pages++;
                if (counts.pages % PROGRESS_INTERVAL == 0) {
                    progress.accept(counts.pages);
                }
                Optional<DictionaryEntry> entry = extractor.extract(page);
                if (entry.isPresent()) {
                    try {
                        index.add(writer.write(entry.get()));
                        counts.entries++;
                    } catch (IOException error) {
                        // Le traitement passé au lecteur ne peut pas lever d'exception contrôlée.
                        throw new UncheckedIOException(error);
                    }
                }
            });
        } catch (UncheckedIOException error) {
            throw error.getCause();
        }
        return new BuildReport(counts.pages, counts.entries);
    }

    /** Compte les pages lues et les entrées écrites pendant la construction. */
    private static final class Counters {
        private long pages;
        private long entries;
    }
}
