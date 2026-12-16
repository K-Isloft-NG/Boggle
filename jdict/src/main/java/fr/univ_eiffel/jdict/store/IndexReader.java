package fr.univ_eiffel.jdict.store;

import java.io.Closeable;
import java.io.IOException;

/** Donne accès aux positions des entrées d'un index. */
public interface IndexReader extends Closeable {
    /**
     * Renvoie le nombre d'entrées dans l'index.
     *
     * @return nombre de positions adressables
     */
    int size();

    /**
     * Renvoie les bornes de l'entrée à la position demandée.
     *
     * @param position numéro de l'entrée, à partir de zéro
     * @return bornes inclusives dans le fichier de définitions
     * @throws IndexOutOfBoundsException si la position est hors de l'index
     * @throws IOException si la lecture échoue ou si les bornes sont invalides
     */
    EntryRange range(int position) throws IOException;
}
