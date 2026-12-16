package fr.univ_eiffel.jdict.store;

import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import fr.univ_eiffel.jdict.text.ConsoleMessages;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONParserConfiguration;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Lit l'en-tête UTF-8 d'un dictionnaire avant les données des entrées. */
public final class DefinitionHeaderReader {
    private static final int MAX_HEADER_BYTES = 4096;
    private static final JSONParserConfiguration STRICT_JSON = new JSONParserConfiguration().withStrictMode();

    private DefinitionHeaderReader() {
    }

    /**
     * Lit et valide la ligne d'en-tête sans décoder les octets qui suivent.
     *
     * @param file chemin du fichier de définitions
     * @return métadonnées de la première ligne
     * @throws DictionaryFormatException si l'en-tête est invalide
     * @throws IOException si le fichier ne peut pas être ouvert ou lu
     */
    public static DefinitionFileHeader read(Path file) throws IOException {
        String message = "En-tete invalide : " + ConsoleMessages.ascii(file.toString());
        try (InputStream input = new BufferedInputStream(Files.newInputStream(file))) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            int value;
            while ((value = input.read()) != -1) {
                if (value == '\n') {
                    return parse(bytes.toByteArray());
                }
                if (bytes.size() == MAX_HEADER_BYTES) {
                    break;
                }
                bytes.write(value);
            }
            throw new DictionaryFormatException(message);
        } catch (CharacterCodingException | JSONException error) {
            throw new DictionaryFormatException(message, error);
        }
    }

    private static DefinitionFileHeader parse(byte[] bytes) throws CharacterCodingException {
        String line = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        JSONObject fields = new JSONObject(line, STRICT_JSON);
        String compression = fields.has("compression") ? fields.getString("compression")
                : DefinitionFileHeader.COMPRESSION_NONE;
        return new DefinitionFileHeader(fields.getString("description"), fields.getString("created_on"),
                fields.getString("language"), compression);
    }
}
