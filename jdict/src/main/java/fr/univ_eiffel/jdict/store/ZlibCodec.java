package fr.univ_eiffel.jdict.store;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Compresse et décompresse une entrée indépendante au format zlib. */
public final class ZlibCodec implements EntryCodec {
    private static final int BUFFER_SIZE = 8192;
    private static final String INVALID_ENTRY = "Entree zlib invalide";

    /** Crée le codec zlib utilisé pour les blocs indépendants. */
    public ZlibCodec() {
    }

    /**
     * Compresse les octets d'une entrée sans ajouter de séparateur.
     *
     * @param line octets UTF-8 d'une entrée sans fin de ligne
     * @return bloc zlib indépendant
     */
    @Override
    public byte[] encode(byte[] line) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            deflater.setInput(line);
            deflater.finish();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER_SIZE];
            while (!deflater.finished()) {
                int count = deflater.deflate(buffer);
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            deflater.end();
        }
    }

    /**
     * Décompresse une entrée et signale les flux invalides ou tronqués.
     *
     * @param stored octets d'un bloc zlib
     * @return octets décompressés de l'entrée
     * @throws IllegalStateException si le bloc est invalide, tronqué ou exige un dictionnaire externe
     */
    @Override
    public byte[] decode(byte[] stored) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(stored);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER_SIZE];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0 && !inflater.finished()) {
                    throw new IllegalStateException(INVALID_ENTRY);
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } catch (DataFormatException error) {
            throw new IllegalStateException(INVALID_ENTRY, error);
        } finally {
            inflater.end();
        }
    }
}
