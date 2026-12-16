package fr.univ_eiffel.jdict.build;

import fr.univ_eiffel.jdict.store.IndexEntry;
import fr.univ_eiffel.jdict.store.IndexOrder;
import fr.univ_eiffel.jdict.text.TextNormalizer;

import java.util.ArrayList;
import java.util.List;

/** Mémorise les positions et les clés utilisées pour trier l'index. */
public final class IndexBuilder {
    private final List<KeyedEntry> entries = new ArrayList<>();

    /** Crée un collecteur de positions initialement vide. */
    public IndexBuilder() {
    }

    /**
     * Ajoute la position en calculant une fois la clé normalisée.
     *
     * @param entry titre et bornes à indexer
     */
    public void add(IndexEntry entry) {
        entries.add(new KeyedEntry(TextNormalizer.normalize(entry.title()), entry));
    }

    /**
     * Renvoie le nombre d'entrées ajoutées.
     *
     * @return nombre de positions ajoutées
     */
    public int size() {
        return entries.size();
    }

    /**
     * Trie les entrées par clé et titre, puis renvoie leurs positions dans cet ordre.
     *
     * @return liste des entrées dans l'ordre d'écriture de l'index
     */
    public List<IndexEntry> sortedEntries() {
        entries.sort((a, b) -> IndexOrder.compare(a.key(), a.entry().title(), b.key(), b.entry().title()));
        List<IndexEntry> sorted = new ArrayList<>(entries.size());
        for (KeyedEntry entry : entries) {
            sorted.add(entry.entry());
        }
        return sorted;
    }

    /** Associe la clé normalisée à la position de son entrée. */
    private record KeyedEntry(String key, IndexEntry entry) {
    }
}
