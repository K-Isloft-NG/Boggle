package fr.univ_eiffel.jdict;

import fr.univ_eiffel.jdict.build.DictionaryBuilder;
import fr.univ_eiffel.jdict.build.IndexBuilder;
import fr.univ_eiffel.jdict.dump.DumpReader;
import fr.univ_eiffel.jdict.language.LanguageExtractor;
import fr.univ_eiffel.jdict.language.LanguageExtractors;
import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.store.BinaryIndexWriter;
import fr.univ_eiffel.jdict.store.Codecs;
import fr.univ_eiffel.jdict.store.DefinitionFileWriter;
import fr.univ_eiffel.jdict.store.DictionaryLocation;
import fr.univ_eiffel.jdict.store.JsonEntrySerializer;
import fr.univ_eiffel.jdict.text.ConsoleMessages;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.time.Clock;

/** Lance la construction d'un dictionnaire depuis un dump bzip2 sur l'entrée standard. */
public final class DictionaryMaker {
    private DictionaryMaker() {
    }

    /**
     * Construit le dictionnaire à partir des arguments de la commande.
     *
     * @param args code de langue et chemin de base, précédé éventuellement de {@code compressed:}
     */
    public static void main(String[] args) {
        int code = run(args, System.in, System.err, Clock.systemUTC());
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, InputStream in, PrintStream err, Clock clock) {
        if (args.length != 2) {
            err.print("Usage : DictionaryMaker <langue> <chemin sans extension>\n");
            return 2;
        }

        LanguageExtractor extractor;
        try {
            extractor = LanguageExtractors.forCode(args[0]);
        } catch (IllegalArgumentException error) {
            err.print(ConsoleMessages.ascii(error.getMessage()) + "\n");
            return 2;
        }

        DictionaryLocation location;
        try {
            location = DictionaryLocation.parse(args[1]);
        } catch (IllegalArgumentException error) {
            err.print("Chemin invalide\n");
            return 2;
        }
        String compression = location.compressedRequested() ? DefinitionFileHeader.COMPRESSION_ZLIB
                : DefinitionFileHeader.COMPRESSION_NONE;
        DefinitionFileHeader header = DefinitionFileHeader.forLanguage(extractor.languageCode(), clock.instant(), compression);
        IndexBuilder index = new IndexBuilder();
        DictionaryBuilder.BuildReport report;
        try {
            try (DumpReader reader = DumpReader.fromBzip2(in);
                    DefinitionFileWriter writer = new DefinitionFileWriter(location.dictFile(), header,
                            new JsonEntrySerializer(), Codecs.forName(compression))) {
                report = new DictionaryBuilder().build(reader, extractor, writer, index,
                        pages -> err.print("Pages lues : " + pages + "\n"));
            }
            new BinaryIndexWriter().write(location.indexFile(), index.sortedEntries());
        } catch (IOException error) {
            err.print("Erreur : " + ConsoleMessages.ascii(error.getMessage()) + "\n");
            return 1;
        }

        err.print("Termine : " + report.pages() + " pages lues, " + report.entries() + " entrees ecrites\n");
        err.print("Index ecrit : " + index.size() + " entrees\n");
        return 0;
    }
}
