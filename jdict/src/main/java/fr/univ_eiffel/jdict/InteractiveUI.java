package fr.univ_eiffel.jdict;

import fr.univ_eiffel.jdict.format.EntryFormatter;
import fr.univ_eiffel.jdict.format.JsonEntryFormatter;
import fr.univ_eiffel.jdict.format.YamlEntryFormatter;
import fr.univ_eiffel.jdict.search.DictionaryLookup;
import fr.univ_eiffel.jdict.search.SearchQuery;
import fr.univ_eiffel.jdict.store.DictionaryLocation;
import fr.univ_eiffel.jdict.text.ConsoleMessages;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Interroge un dictionnaire au cours d'une session en ligne de commande. */
public final class InteractiveUI {
    private static final String HELP = """
            Commandes :
              mot          definitions du mot exact (JSON)
              MOT          toutes les formes de ce mot normalise (JSON)
              yaml:mot     meme recherche, resultat en YAML
              :help        affiche cette aide
              :quit        quitte (ou fin de l'entree)
            """;

    private InteractiveUI() {
    }

    /**
     * Lance la session sur les flux standard.
     *
     * @param args chemin de base, précédé éventuellement de {@code --machine}
     */
    public static void main(String[] args) {
        int code = run(args, System.in, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, InputStream in, OutputStream out, PrintStream err) {
        String path = dictionaryPath(args);
        if (path == null) {
            err.print("Usage : InteractiveUI [--machine] <chemin sans extension>\n");
            return 2;
        }
        boolean machine = args.length == 2;

        DictionaryLocation location;
        try {
            location = DictionaryLocation.parse(path);
        } catch (IllegalArgumentException error) {
            err.print("Chemin invalide\n");
            return 2;
        }

        try (DictionaryLookup lookup = DictionaryLookup.open(location.base())) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            if (!machine) {
                err.print("Dictionnaire ouvert. Tapez un mot, :help pour l'aide, :quit pour quitter.\n");
            }
            session(lookup, reader, out, err, machine);
            if (!machine) {
                err.print("Au revoir\n");
            }
            return 0;
        } catch (IOException error) {
            printError(err, error);
            return 1;
        }
    }

    /** Renvoie le chemin du dictionnaire, ou null si les arguments sont invalides. */
    private static String dictionaryPath(String[] args) {
        if (args.length == 1 && !args[0].startsWith("--")) {
            return args[0];
        }
        if (args.length == 2 && args[0].equals("--machine") && !args[1].startsWith("--")) {
            return args[1];
        }
        return null;
    }

    private static void session(DictionaryLookup lookup, BufferedReader reader, OutputStream out, PrintStream err,
            boolean machine)
            throws IOException {
        while (true) {
            if (!machine) {
                err.print("> ");
                err.flush();
            }
            String line = reader.readLine();
            if (line == null) {
                return;
            }
            String command = line.strip();
            if (command.isEmpty()) {
                continue;
            }
            if (command.equals(":quit")) {
                return;
            }
            if (command.equals(":help")) {
                out.write(HELP.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } else if (command.startsWith(":")) {
                err.print("Commande inconnue : " + ConsoleMessages.ascii(command) + ". Tapez :help.\n");
            } else {
                search(lookup, command, out, err);
            }
            if (machine) {
                out.write('\n');
                out.flush();
            }
        }
    }

    private static void search(DictionaryLookup lookup, String command, OutputStream out, PrintStream err) {
        SearchQuery query;
        try {
            query = SearchQuery.parse(command);
        } catch (IllegalArgumentException error) {
            err.print("Requete vide\n");
            return;
        }

        try {
            List<String> results = lookup.find(query);
            if (results.isEmpty()) {
                err.print("Aucune entree trouvee\n");
                return;
            }
            EntryFormatter formatter = query.yaml() ? new YamlEntryFormatter() : new JsonEntryFormatter();
            for (String line : results) {
                out.write(formatter.format(line).getBytes(StandardCharsets.UTF_8));
            }
            out.flush();
        } catch (IOException error) {
            printError(err, error);
        }
    }

    private static void printError(PrintStream err, IOException error) {
        err.print("Erreur : " + ConsoleMessages.ascii(error.getMessage()) + "\n");
    }
}
