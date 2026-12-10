package fr.univ_eiffel.jdict.store;

import fr.univ_eiffel.jdict.model.DefinitionFileHeader;
import fr.univ_eiffel.jdict.model.DictionaryFormatException;
import fr.univ_eiffel.jdict.text.ConsoleMessages;

/** Associe un nom de compression à son codec. */
public final class Codecs {
    private Codecs() {
    }

    /** Renvoie le codec associé à la compression indiquée. */
    public static EntryCodec forName(String name) throws DictionaryFormatException {
        if (DefinitionFileHeader.COMPRESSION_NONE.equals(name)) {
            return new PlainCodec();
        }
        if (DefinitionFileHeader.COMPRESSION_ZLIB.equals(name)) {
            return new ZlibCodec();
        }
        throw new DictionaryFormatException("Compression inconnue : " + ConsoleMessages.ascii(name));
    }
}
