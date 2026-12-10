package fr.univ_eiffel.jdict.store;

import java.nio.file.Path;

/** Regroupe le chemin de base d'un dictionnaire et l'option de compression. */
public record DictionaryLocation(Path base, boolean compressedRequested) {
    public static final String PREFIX = "compressed:";

    /** Retire le préfixe de compression éventuel et valide le chemin. */
    public static DictionaryLocation parse(String argument) {
        boolean compressed = argument.startsWith(PREFIX);
        String name = compressed ? argument.substring(PREFIX.length()) : argument;
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Chemin invalide");
        }
        return new DictionaryLocation(Path.of(name), compressed);
    }

    /** Renvoie le chemin du fichier de définitions. */
    public Path dictFile() {
        return Path.of(base + ".dict");
    }

    /** Renvoie le chemin du fichier d'index. */
    public Path indexFile() {
        return Path.of(base + ".index");
    }
}
