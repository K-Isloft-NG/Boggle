package fr.univ_eiffel.jdict.model;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * Contient les métadonnées de la première ligne du fichier de définitions.
 *
 * @param description description du fichier
 * @param createdOn date de création telle qu'elle figure dans l'en-tête
 * @param language code de la langue
 * @param compression nom du codec de stockage
 */
public record DefinitionFileHeader(String description, String createdOn, String language, String compression) {
    /** Nom du codec qui conserve les entrées en clair. */
    public static final String COMPRESSION_NONE = "none";
    /** Nom du codec qui compresse chaque entrée en zlib. */
    public static final String COMPRESSION_ZLIB = "zlib";

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    /**
     * Vérifie que chaque champ est présent.
     *
     * @param description description du fichier
     * @param createdOn date de création telle qu'elle figure dans l'en-tête
     * @param language code de la langue
     * @param compression nom du codec de stockage
     * @throws NullPointerException si un champ est absent
     */
    public DefinitionFileHeader {
        Objects.requireNonNull(description);
        Objects.requireNonNull(createdOn);
        Objects.requireNonNull(language);
        Objects.requireNonNull(compression);
    }

    /**
     * Construit l'en-tête d'un dictionnaire non compressé.
     *
     * @param description description du fichier
     * @param createdOn date de création telle qu'elle figure dans l'en-tête
     * @param language code de la langue
     * @throws NullPointerException si un champ est absent
     */
    public DefinitionFileHeader(String description, String createdOn, String language) {
        this(description, createdOn, language, COMPRESSION_NONE);
    }

    /**
     * Construit l'en-tête d'un dictionnaire avec une date de création en UTC.
     *
     * @param language code de la langue
     * @param createdAt instant de création
     * @return en-tête indiquant un stockage sans compression
     */
    public static DefinitionFileHeader forLanguage(String language, Instant createdAt) {
        return forLanguage(language, createdAt, COMPRESSION_NONE);
    }

    /**
     * Construit l'en-tête avec une date UTC et un mode de compression.
     *
     * @param language code de la langue
     * @param createdAt instant de création
     * @param compression nom du codec de stockage
     * @return en-tête contenant la date et le mode de stockage demandés
     */
    public static DefinitionFileHeader forLanguage(String language, Instant createdAt, String compression) {
        return new DefinitionFileHeader("definition file", DATE_FORMAT.format(createdAt), language, compression);
    }

    /**
     * Indique si l'en-tête demande un codec de compression.
     *
     * @return {@code true} si le mode de stockage diffère de {@code none}
     */
    public boolean compressed() {
        return !COMPRESSION_NONE.equals(compression);
    }
}
