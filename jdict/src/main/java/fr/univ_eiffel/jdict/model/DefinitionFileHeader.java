package fr.univ_eiffel.jdict.model;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/** Contient les métadonnées de la première ligne du fichier de définitions. */
public record DefinitionFileHeader(String description, String createdOn, String language, String compression) {
    public static final String COMPRESSION_NONE = "none";
    public static final String COMPRESSION_ZLIB = "zlib";

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    /** Vérifie que chaque champ est présent. */
    public DefinitionFileHeader {
        Objects.requireNonNull(description);
        Objects.requireNonNull(createdOn);
        Objects.requireNonNull(language);
        Objects.requireNonNull(compression);
    }

    /** Construit l'en-tête d'un dictionnaire non compressé. */
    public DefinitionFileHeader(String description, String createdOn, String language) {
        this(description, createdOn, language, COMPRESSION_NONE);
    }

    /** Construit l'en-tête d'un dictionnaire avec une date de création en UTC. */
    public static DefinitionFileHeader forLanguage(String language, Instant createdAt) {
        return forLanguage(language, createdAt, COMPRESSION_NONE);
    }

    /** Construit l'en-tête avec une date UTC et un mode de compression. */
    public static DefinitionFileHeader forLanguage(String language, Instant createdAt, String compression) {
        return new DefinitionFileHeader("definition file", DATE_FORMAT.format(createdAt), language, compression);
    }

    /** Indique si l'en-tête demande un codec de compression. */
    public boolean compressed() {
        return !COMPRESSION_NONE.equals(compression);
    }
}
