package fr.univ_eiffel.jdict.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Représente un mot et ses définitions, dans l'ordre de la page.
 *
 * @param title titre exact du mot
 * @param definitions définitions regroupées par type dans l'ordre d'insertion
 */
public record DictionaryEntry(String title, Map<String, List<String>> definitions) {
    /**
     * Vérifie les données et copie les définitions dans leur ordre.
     *
     * @param title titre exact du mot
     * @param definitions définitions à copier, classées par type
     * @throws NullPointerException si le titre, la table, un type, une liste ou une définition est absent
     * @throws IllegalArgumentException si le titre est blanc, la table est vide ou une liste de définitions est vide
     */
    public DictionaryEntry {
        if (Objects.requireNonNull(title, "Le titre est obligatoire.").isBlank()) {
            throw new IllegalArgumentException("Le titre est vide.");
        }
        if (Objects.requireNonNull(definitions, "Les definitions sont obligatoires.").isEmpty()) {
            throw new IllegalArgumentException("Les definitions sont vides.");
        }

        Map<String, List<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> type : definitions.entrySet()) {
            String name = Objects.requireNonNull(type.getKey(), "Le type est obligatoire.");
            List<String> values = List.copyOf(type.getValue());
            if (values.isEmpty()) {
                throw new IllegalArgumentException("La liste de definitions est vide.");
            }
            copy.put(name, values);
        }
        definitions = Collections.unmodifiableMap(copy);
    }
}
