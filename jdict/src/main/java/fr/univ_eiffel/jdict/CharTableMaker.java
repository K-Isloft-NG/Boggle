package fr.univ_eiffel.jdict;

import fr.univ_eiffel.jdict.export.CharTableBuilder;
import fr.univ_eiffel.jdict.export.CharWeight;
import fr.univ_eiffel.jdict.store.DefinitionFileReader;
import fr.univ_eiffel.jdict.store.DictionaryLocation;
import fr.univ_eiffel.jdict.text.ConsoleMessages;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.List;

/** Exporte la table des lettres pondérées pour le moteur Boggle. */
public final class CharTableMaker {
    private CharTableMaker() {
    }

    /**
     * Écrit la table de lettres sur la sortie standard.
     *
     * @param args chemin de base du dictionnaire
     */
    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, OutputStream out, PrintStream err) {
        if (args.length != 1) {
            err.print("Usage : CharTableMaker <chemin sans extension>\n");
            return 2;
        }

        DictionaryLocation location;
        try {
            location = DictionaryLocation.parse(args[0]);
        } catch (IllegalArgumentException error) {
            err.print("Chemin invalide\n");
            return 2;
        }
        CharTableBuilder builder = new CharTableBuilder();
        long count;
        List<CharWeight> weights;
        try (DefinitionFileReader reader = new DefinitionFileReader(location.dictFile())) {
            count = reader.forEachEntry(builder::accept);
            weights = builder.build();
            CharTableBuilder.write(weights, out);
        } catch (IOException error) {
            err.print("Erreur : " + ConsoleMessages.ascii(error.getMessage()) + "\n");
            return 1;
        }
        err.print("Termine : " + count + " entrees lues, " + weights.size() + " lignes ecrites\n");
        return 0;
    }
}
