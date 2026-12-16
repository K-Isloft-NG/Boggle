package fr.univ_eiffel.jdict.model;

import java.util.Objects;

/**
 * Contient le titre et le texte d'une page du Wiktionnaire.
 *
 * @param title titre de la page
 * @param text texte brut en syntaxe MediaWiki
 */
public record WikiPage(String title, String text) {
    /**
     * Vérifie que le titre et le texte sont présents.
     *
     * @param title titre de la page
     * @param text texte brut en syntaxe MediaWiki
     * @throws NullPointerException si le titre ou le texte est absent
     */
    public WikiPage {
        Objects.requireNonNull(title, "Le titre de la page est obligatoire.");
        Objects.requireNonNull(text, "Le texte de la page est obligatoire.");
    }
}
