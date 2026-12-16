package fr.univ_eiffel.jdict.store;

import java.nio.file.Path;

/**
 * Regroupe le chemin de base d'un dictionnaire et l'option de compression.
 *
 * @param base chemin du dictionnaire sans extension
 * @param compressedRequested indication de compression demandée à la création
 */
public record DictionaryLocation(Path base, boolean compressedRequested) {
    /** Préfixe de chemin qui demande la compression à la création. */
    public static final String PREFIX = "compressed:";

    /**
     * Retire le préfixe de compression éventuel et valide le chemin.
     *
     * @param argument chemin de base précédé éventuellement de {@code compressed:}
     * @return chemin de base et indication de compression
     * @throws IllegalArgumentException si le chemin est vide ou invalide
     */
    public static DictionaryLocation parse(String argument) {
        boolean compressed = argument.startsWith(PREFIX);
        String name = compressed ? argument.substring(PREFIX.length()) : argument;
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Chemin invalide");
        }
        return new DictionaryLocation(Path.of(name), compressed);
    }

    /**
     * Renvoie le chemin du fichier de définitions.
     *
     * @return chemin de base suivi de {@code .dict}
     */
    public Path dictFile() {
        return Path.of(base + ".dict");
    }

    /**
     * Renvoie le chemin du fichier d'index.
     *
     * @return chemin de base suivi de {@code .index}
     */
    public Path indexFile() {
        return Path.of(base + ".index");
    }
}
