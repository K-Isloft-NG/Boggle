package fr.univ_eiffel.jdict.store;

/** Convertit les octets d'une ligne vers et depuis leur format de stockage. */
public interface EntryCodec {
    /**
     * Prépare les octets d'une ligne avant son écriture.
     *
     * @param line octets UTF-8 de la ligne sans son séparateur
     * @return octets à écrire dans le dictionnaire
     */
    byte[] encode(byte[] line);

    /**
     * Retrouve les octets de la ligne à partir des octets stockés.
     *
     * @param stored octets lus à la position de l'entrée
     * @return octets UTF-8 de la ligne sans son séparateur
     * @throws IllegalStateException si le codec signale un bloc invalide
     */
    byte[] decode(byte[] stored);
}
