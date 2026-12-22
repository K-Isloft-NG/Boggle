--
-- PostgreSQL database dump
--

\restrict pn8wwI1EhEzcGmetVUHBqgE0t6fBhsIeatDNY4q7wzqCvmEmpuQ0tUr2KrbblNE

-- Dumped from database version 18.7 (1a43115)
-- Dumped by pg_dump version 18.6 (Ubuntu 18.6-0ubuntu0.26.04.1)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: boggle; Type: SCHEMA; Schema: -; Owner: -
--

CREATE SCHEMA boggle;


--
-- Name: afficher_partie(integer); Type: FUNCTION; Schema: boggle; Owner: -
--

CREATE FUNCTION boggle.afficher_partie(p_id_partie integer) RETURNS TABLE(id_partie integer, statut text, date_debut timestamp with time zone, date_fin timestamp with time zone, dictionnaire text, grille text, joueur text, rang integer, score_joueur integer, mot text, chemin text, t_ms integer, valide boolean, points integer, motif_rejet text, abandon_t_ms integer)
    LANGUAGE sql STABLE STRICT
    AS $$
    SELECT p.id_partie, p.statut::text, p.date_debut, p.date_fin,
           d.code_langue::text || ' ' || d.version, g.grille, u.pseudo::text,
           (c.valeur->>'rang')::integer, (j.valeur->>'score')::integer,
           pr.valeur->>'mot', ch.chemin, (pr.valeur->>'t_ms')::integer,
           (pr.valeur->>'valide')::boolean, (pr.valeur->>'points')::integer,
           pr.valeur->>'motif_rejet', (j.valeur->>'abandon_t_ms')::integer
    FROM boggle.partie p
    JOIN boggle.dictionnaire d ON d.id_dictionnaire = p.id_dictionnaire
    CROSS JOIN LATERAL (
        SELECT string_agg(l.cases, ' | ' ORDER BY l.numero) AS grille
        FROM (
            SELECT (ca.position - 1) / (p.donnees#>>'{config,colonnes}')::integer AS numero,
                   string_agg(ca.lettre, ' ' ORDER BY ca.position) AS cases
            FROM jsonb_array_elements_text(p.donnees->'grille')
                 WITH ORDINALITY AS ca(lettre, position)
            GROUP BY (ca.position - 1) / (p.donnees#>>'{config,colonnes}')::integer
        ) l
    ) g
    -- Les jointures externes gardent la partie ou le joueur si le tableau est vide.
    LEFT JOIN LATERAL jsonb_array_elements(p.donnees->'joueurs') AS j(valeur) ON true
    LEFT JOIN public.php_utilisateurs u ON u.id = (j.valeur->>'id_utilisateur')::integer
    LEFT JOIN LATERAL jsonb_array_elements(
        CASE WHEN jsonb_typeof(p.donnees#>'{resultat,classement}') = 'array'
             THEN p.donnees#>'{resultat,classement}' ELSE '[]'::jsonb END
    ) AS c(valeur) ON c.valeur->'id_utilisateur' = j.valeur->'id_utilisateur'
    LEFT JOIN LATERAL jsonb_array_elements(
        CASE WHEN jsonb_typeof(j.valeur->'propositions') = 'array'
             THEN j.valeur->'propositions' ELSE '[]'::jsonb END
    ) AS pr(valeur) ON true
    CROSS JOIN LATERAL (
        SELECT string_agg(i.indice, ' > ' ORDER BY i.position) AS chemin
        FROM jsonb_array_elements_text(
            CASE WHEN jsonb_typeof(pr.valeur->'chemin') = 'array'
                 THEN pr.valeur->'chemin' ELSE '[]'::jsonb END
        ) WITH ORDINALITY AS i(indice, position)
    ) ch
    WHERE p.id_partie = p_id_partie
    ORDER BY (c.valeur->>'rang')::integer NULLS LAST, u.pseudo, (pr.valeur->>'t_ms')::integer;
$$;


--
-- Name: FUNCTION afficher_partie(p_id_partie integer); Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON FUNCTION boggle.afficher_partie(p_id_partie integer) IS 'Affiche la grille, les joueurs et leurs propositions, avec le classement enregistré.';


--
-- Name: classement_partie(integer); Type: FUNCTION; Schema: boggle; Owner: -
--

CREATE FUNCTION boggle.classement_partie(p_id_partie integer) RETURNS TABLE(rang integer, id_utilisateur integer, pseudo text, score integer)
    LANGUAGE sql STABLE STRICT
    AS $$
    WITH joueurs AS (
        SELECT (j.valeur->>'id_utilisateur')::integer AS id_utilisateur,
               (j.valeur->>'score')::integer AS score
        FROM boggle.partie p
        CROSS JOIN LATERAL jsonb_array_elements(p.donnees->'joueurs') AS j(valeur)
        WHERE p.id_partie = p_id_partie
    ), classes AS (
        SELECT rank() OVER (ORDER BY j.score DESC)::integer AS rang,
               j.id_utilisateur, j.score
        FROM joueurs j
    )
    SELECT c.rang, c.id_utilisateur, u.pseudo::text, c.score
    FROM classes c
    LEFT JOIN public.php_utilisateurs u ON u.id = c.id_utilisateur
    ORDER BY c.rang, u.pseudo;
$$;


--
-- Name: FUNCTION classement_partie(p_id_partie integer); Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON FUNCTION boggle.classement_partie(p_id_partie integer) IS 'Classe les joueurs par leur score enregistré, avec un même rang pour les ex aequo.';


--
-- Name: controler_partie(integer); Type: FUNCTION; Schema: boggle; Owner: -
--

CREATE FUNCTION boggle.controler_partie(p_id_partie integer) RETURNS TABLE(controle text, ecarts integer)
    LANGUAGE sql STABLE STRICT
    AS $_$
    WITH partie_lue AS (
        SELECT p.id_partie, p.statut, p.donnees, p.donnees#>'{resultat,classement}' AS classement,
               CASE WHEN jsonb_typeof(p.donnees#>'{config,colonnes}') = 'number'
                    THEN (p.donnees#>>'{config,colonnes}')::numeric END AS colonnes,
               CASE WHEN jsonb_typeof(p.donnees#>'{config,duree_s}') = 'number'
                    THEN (p.donnees#>>'{config,duree_s}')::numeric END AS duree_s
        FROM boggle.partie p
        WHERE p.id_partie = p_id_partie
    ), joueurs AS (
        SELECT j.position AS position_joueur, j.valeur,
               CASE WHEN jsonb_typeof(j.valeur->'id_utilisateur') = 'number'
                    THEN (j.valeur->>'id_utilisateur')::numeric END AS id_utilisateur,
               CASE WHEN jsonb_typeof(j.valeur->'score') = 'number'
                    THEN (j.valeur->>'score')::numeric END AS score,
               CASE WHEN jsonb_typeof(j.valeur->'abandon_t_ms') = 'number'
                    THEN (j.valeur->>'abandon_t_ms')::numeric END AS abandon_t_ms
        FROM partie_lue p
        CROSS JOIN LATERAL jsonb_array_elements(
            CASE WHEN jsonb_typeof(p.donnees->'joueurs') = 'array'
                 THEN p.donnees->'joueurs' ELSE '[]'::jsonb END
        ) WITH ORDINALITY AS j(valeur, position)
    ), propositions AS (
        SELECT j.position_joueur, pr.position AS position_proposition,
               pr.valeur->>'mot' AS mot, pr.valeur->'chemin' AS chemin,
               pr.valeur->>'motif_rejet' AS motif_rejet,
               CASE WHEN jsonb_typeof(pr.valeur->'valide') = 'boolean'
                    THEN (pr.valeur->>'valide')::boolean END AS valide,
               CASE WHEN jsonb_typeof(pr.valeur->'points') = 'number'
                         AND pr.valeur->>'points' ~ '^-?[0-9]{1,10}$'
                    THEN (pr.valeur->>'points')::bigint END AS points,
               CASE WHEN jsonb_typeof(pr.valeur->'t_ms') = 'number'
                    THEN (pr.valeur->>'t_ms')::numeric END AS t_ms
        FROM joueurs j
        CROSS JOIN LATERAL jsonb_array_elements(
            CASE WHEN jsonb_typeof(j.valeur->'propositions') = 'array'
                 THEN j.valeur->'propositions' ELSE '[]'::jsonb END
        ) WITH ORDINALITY AS pr(valeur, position)
    ), sommes AS (
        SELECT pr.position_joueur, sum(pr.points) FILTER (WHERE pr.valide) AS points_valides
        FROM propositions pr
        GROUP BY pr.position_joueur
    ), doublons AS (
        SELECT count(*) - 1 AS repetitions
        FROM propositions pr
        WHERE pr.valide IS TRUE
        GROUP BY pr.position_joueur, pr.mot
        HAVING count(*) > 1
    ), classement_attendu AS (
        SELECT j.id_utilisateur, j.score, rank() OVER (ORDER BY j.score DESC NULLS LAST) AS rang
        FROM joueurs j
    ), classement_lu AS (
        SELECT CASE WHEN jsonb_typeof(c.valeur->'id_utilisateur') = 'number'
                    THEN (c.valeur->>'id_utilisateur')::numeric END AS id_utilisateur,
               CASE WHEN jsonb_typeof(c.valeur->'score') = 'number'
                    THEN (c.valeur->>'score')::numeric END AS score,
               CASE WHEN jsonb_typeof(c.valeur->'rang') = 'number'
                    THEN (c.valeur->>'rang')::numeric END AS rang
        FROM partie_lue p
        CROSS JOIN LATERAL jsonb_array_elements(
            CASE WHEN jsonb_typeof(p.classement) = 'array' THEN p.classement ELSE '[]'::jsonb END
        ) AS c(valeur)
    ), ecarts_classement AS (
        (SELECT a.id_utilisateur, a.score, a.rang FROM classement_attendu a
         EXCEPT ALL SELECT l.id_utilisateur, l.score, l.rang FROM classement_lu l)
        UNION ALL
        (SELECT l.id_utilisateur, l.score, l.rang FROM classement_lu l
         EXCEPT ALL SELECT a.id_utilisateur, a.score, a.rang FROM classement_attendu a)
    ), cases AS (
        SELECT ca.position - 1 AS indice,
               CASE WHEN jsonb_typeof(ca.valeur) = 'string' THEN ca.valeur#>>'{}' END AS lettre
        FROM partie_lue p
        CROSS JOIN LATERAL jsonb_array_elements(
            CASE WHEN jsonb_typeof(p.donnees->'grille') = 'array'
                 THEN p.donnees->'grille' ELSE '[]'::jsonb END
        ) WITH ORDINALITY AS ca(valeur, position)
    ), indices_lus AS (
        SELECT pr.position_joueur, pr.position_proposition, i.position,
               CASE WHEN jsonb_typeof(i.valeur) = 'number' THEN (i.valeur#>>'{}')::numeric END AS indice
        FROM propositions pr
        CROSS JOIN LATERAL jsonb_array_elements(
            CASE WHEN jsonb_typeof(pr.chemin) = 'array' THEN pr.chemin ELSE '[]'::jsonb END
        ) WITH ORDINALITY AS i(valeur, position)
    ), coordonnees AS (
        -- La jointure retrouve la lettre et exclut les indices hors de la grille.
        -- Le quotient et le reste donnent la ligne et la colonne de chaque case.
        SELECT i.position_joueur, i.position_proposition, i.position, c.indice, c.lettre,
               CASE WHEN p.colonnes BETWEEN 1 AND 2147483647
                    THEN c.indice / p.colonnes::integer END AS ligne,
               CASE WHEN p.colonnes BETWEEN 1 AND 2147483647
                    THEN c.indice % p.colonnes::integer END AS colonne
        FROM indices_lus i
        CROSS JOIN partie_lue p
        LEFT JOIN cases c ON c.indice = i.indice
    ), pas AS (
        SELECT c.*, lag(c.ligne) OVER trajet AS ligne_precedente,
                    lag(c.colonne) OVER trajet AS colonne_precedente
        FROM coordonnees c
        WINDOW trajet AS (PARTITION BY c.position_joueur, c.position_proposition ORDER BY c.position)
    ), chemins AS (
        SELECT c.position_joueur, c.position_proposition,
               string_agg(c.lettre, '' ORDER BY c.position) AS mot_reconstitue,
               count(DISTINCT c.indice) = count(*) AND count(c.lettre) = count(*)
                   AND bool_and(c.position = 1 OR (
                       abs(c.ligne - c.ligne_precedente) <= 1
                       AND abs(c.colonne - c.colonne_precedente) <= 1
                   )) AS valide
        FROM pas c
        GROUP BY c.position_joueur, c.position_proposition
    )
    SELECT v.code, v.nombre::integer
    FROM (VALUES
        (1, 'partie_existe', (NOT EXISTS (SELECT 1 FROM partie_lue))::integer),
        (2, 'joueurs_sans_participation', (
            SELECT count(*) FROM joueurs j
            WHERE NOT EXISTS (
                SELECT 1 FROM boggle.participation pa
                WHERE pa.id_partie = p_id_partie AND pa.id_utilisateur = j.id_utilisateur
            )
        )),
        (3, 'participations_hors_json', (
            SELECT count(*) FROM boggle.participation pa
            JOIN partie_lue p ON p.id_partie = pa.id_partie
            WHERE NOT EXISTS (SELECT 1 FROM joueurs j WHERE j.id_utilisateur = pa.id_utilisateur)
        )),
        (4, 'score_somme_points', (
            SELECT count(*) FROM joueurs j
            LEFT JOIN sommes s ON s.position_joueur = j.position_joueur
            WHERE j.score IS DISTINCT FROM coalesce(s.points_valides, 0)
        )),
        (5, 'proposition_incoherente', (
            SELECT count(*) FROM propositions pr
            WHERE NOT coalesce(
                (pr.valide AND pr.points >= 1 AND pr.motif_rejet IS NULL)
                OR (NOT pr.valide AND pr.points = 0 AND pr.motif_rejet IN
                    ('absent_grille', 'absent_dictionnaire', 'trop_court', 'doublon')),
                false
            )
        )),
        (6, 'doublon_non_signale', (SELECT coalesce(sum(d.repetitions), 0) FROM doublons d)),
        (7, 'classement_incoherent', (
            SELECT count(*) FROM partie_lue p
            WHERE CASE WHEN p.statut = 'terminee'
                       THEN jsonb_typeof(p.classement) IS DISTINCT FROM 'array'
                            OR EXISTS (SELECT 1 FROM ecarts_classement)
                       ELSE p.donnees ? 'resultat' END
        )),
        (8, 'cases_invalides', (
            SELECT count(*) FROM cases c WHERE NOT coalesce(c.lettre ~ '^[A-Z]{1,2}$', false)
        )),
        (9, 'chemins_incoherents', (
            SELECT count(*) FROM propositions pr
            LEFT JOIN chemins c ON c.position_joueur = pr.position_joueur
                               AND c.position_proposition = pr.position_proposition
            WHERE pr.chemin <> 'null'::jsonb
              AND NOT coalesce(c.valide AND c.mot_reconstitue = pr.mot, false)
        )),
        (10, 'chemin_absent_incoherent', (
            SELECT count(*) FROM propositions pr
            WHERE pr.valide IS FALSE AND pr.motif_rejet = 'absent_grille' AND pr.chemin <> 'null'::jsonb
        )),
        (11, 'abandon_incoherent', (
            SELECT count(*) FROM joueurs j CROSS JOIN partie_lue p
            WHERE j.valeur->'abandon_t_ms' <> 'null'::jsonb
              AND NOT CASE
                    WHEN p.duree_s BETWEEN 0 AND 2147483647 AND j.abandon_t_ms >= 0
                         AND j.abandon_t_ms = trunc(j.abandon_t_ms)
                    THEN j.abandon_t_ms <= p.duree_s * 1000
                         AND NOT EXISTS (
                             SELECT 1 FROM propositions pr
                             WHERE pr.position_joueur = j.position_joueur AND pr.t_ms > j.abandon_t_ms
                         )
                    ELSE false END
        ))
    ) AS v(ordre, code, nombre)
    ORDER BY v.ordre;
$_$;


--
-- Name: FUNCTION controler_partie(p_id_partie integer); Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON FUNCTION boggle.controler_partie(p_id_partie integer) IS 'Vérifie onze invariants de cohérence entre la partie, son JSON et les participations.';


--
-- Name: enregistrer_partie(integer, text, timestamp with time zone, timestamp with time zone, jsonb); Type: FUNCTION; Schema: boggle; Owner: -
--

CREATE FUNCTION boggle.enregistrer_partie(p_id_dictionnaire integer, p_statut text, p_date_debut timestamp with time zone, p_date_fin timestamp with time zone, p_donnees jsonb) RETURNS integer
    LANGUAGE sql
    AS $$
    WITH joueurs AS (
        SELECT (j.valeur->>'id_utilisateur')::integer AS id_utilisateur, j.valeur
        FROM jsonb_array_elements(
            CASE WHEN jsonb_typeof(p_donnees->'joueurs') = 'array'
                 THEN p_donnees->'joueurs' ELSE '[]'::jsonb END
        ) AS j(valeur)
    ), classes AS (
        -- Le score vient du jeu. Seul le rang est calculé ici.
        SELECT j.id_utilisateur, (j.valeur->>'score')::integer AS score,
               rank() OVER (ORDER BY (j.valeur->>'score')::integer DESC) AS rang
        FROM joueurs j
    ), nouvelle_partie AS (
        INSERT INTO boggle.partie AS p (id_dictionnaire, statut, date_creation, date_debut, date_fin, donnees)
        SELECT p_id_dictionnaire, p_statut,
               -- Une partie saisie après son début doit garder une chronologie valide.
               CASE WHEN p_date_debut IS NULL THEN now() ELSE least(now(), p_date_debut) END,
               p_date_debut, p_date_fin,
               CASE WHEN p_statut = 'terminee' AND jsonb_typeof(p_donnees) = 'object'
                    THEN jsonb_set(p_donnees, '{resultat}', jsonb_build_object('classement', (
                        SELECT coalesce(jsonb_agg(
                            jsonb_build_object('id_utilisateur', c.id_utilisateur, 'rang', c.rang, 'score', c.score)
                            ORDER BY c.rang, c.id_utilisateur
                        ), '[]'::jsonb)
                        FROM classes c
                    )))
                    ELSE p_donnees
               END
        RETURNING p.id_partie
    ), nouvelles_participations AS (
        -- RETURNING transmet l'identifiant. Les deux INSERT réussissent ou échouent ensemble.
        INSERT INTO boggle.participation (id_partie, id_utilisateur)
        SELECT p.id_partie, j.id_utilisateur
        FROM nouvelle_partie p CROSS JOIN joueurs j
    )
    SELECT p.id_partie FROM nouvelle_partie p;
$$;


--
-- Name: FUNCTION enregistrer_partie(p_id_dictionnaire integer, p_statut text, p_date_debut timestamp with time zone, p_date_fin timestamp with time zone, p_donnees jsonb); Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON FUNCTION boggle.enregistrer_partie(p_id_dictionnaire integer, p_statut text, p_date_debut timestamp with time zone, p_date_fin timestamp with time zone, p_donnees jsonb) IS 'Insère une partie et ses participations ensemble. Pour une partie terminée, reconstruit le classement.';


--
-- Name: parties_du_joueur(integer); Type: FUNCTION; Schema: boggle; Owner: -
--

CREATE FUNCTION boggle.parties_du_joueur(p_id_utilisateur integer) RETURNS TABLE(id_partie integer, statut text, date_debut timestamp with time zone, score integer, rang integer, nb_joueurs integer, adversaires text, mots_trouves integer)
    LANGUAGE sql STABLE STRICT
    AS $$
    SELECT p.id_partie, p.statut::text, p.date_debut, (j.valeur->>'score')::integer,
           (c.valeur->>'rang')::integer, jsonb_array_length(p.donnees->'joueurs'),
           (SELECT string_agg(u.pseudo::text, ', ' ORDER BY u.pseudo)
            FROM boggle.participation autre
            JOIN public.php_utilisateurs u ON u.id = autre.id_utilisateur
            WHERE autre.id_partie = p.id_partie AND autre.id_utilisateur <> pa.id_utilisateur),
           (SELECT count(*)::integer
            FROM jsonb_array_elements(
                CASE WHEN jsonb_typeof(j.valeur->'propositions') = 'array'
                     THEN j.valeur->'propositions' ELSE '[]'::jsonb END
            ) AS proposition(valeur)
            WHERE proposition.valeur->'valide' = 'true'::jsonb)
    FROM boggle.participation pa
    JOIN boggle.partie p ON p.id_partie = pa.id_partie
    LEFT JOIN LATERAL jsonb_array_elements(p.donnees->'joueurs') AS j(valeur)
        ON j.valeur->'id_utilisateur' = to_jsonb(pa.id_utilisateur)
    LEFT JOIN LATERAL jsonb_array_elements(
        CASE WHEN p.statut = 'terminee' AND jsonb_typeof(p.donnees#>'{resultat,classement}') = 'array'
             THEN p.donnees#>'{resultat,classement}' ELSE '[]'::jsonb END
    ) AS c(valeur) ON c.valeur->'id_utilisateur' = to_jsonb(pa.id_utilisateur)
    WHERE pa.id_utilisateur = p_id_utilisateur
    ORDER BY p.date_debut DESC NULLS LAST, p.id_partie DESC;
$$;


--
-- Name: FUNCTION parties_du_joueur(p_id_utilisateur integer); Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON FUNCTION boggle.parties_du_joueur(p_id_utilisateur integer) IS 'Liste les parties du joueur, ses adversaires et son nombre de mots trouvés.';


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: dictionnaire; Type: TABLE; Schema: boggle; Owner: -
--

CREATE TABLE boggle.dictionnaire (
    id_dictionnaire integer NOT NULL,
    code_langue character(2) NOT NULL,
    libelle character varying(100) NOT NULL,
    version character varying(20) NOT NULL,
    nb_mots integer,
    CONSTRAINT ck_dictionnaire_code_langue CHECK ((code_langue ~ '^[a-z]{2}$'::text)),
    CONSTRAINT ck_dictionnaire_nb_mots CHECK ((nb_mots > 0))
);


--
-- Name: TABLE dictionnaire; Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON TABLE boggle.dictionnaire IS 'Dictionnaires de référence utilisés par le moteur de jeu (L1).';


--
-- Name: dictionnaire_id_dictionnaire_seq; Type: SEQUENCE; Schema: boggle; Owner: -
--

CREATE SEQUENCE boggle.dictionnaire_id_dictionnaire_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: dictionnaire_id_dictionnaire_seq; Type: SEQUENCE OWNED BY; Schema: boggle; Owner: -
--

ALTER SEQUENCE boggle.dictionnaire_id_dictionnaire_seq OWNED BY boggle.dictionnaire.id_dictionnaire;


--
-- Name: participation; Type: TABLE; Schema: boggle; Owner: -
--

CREATE TABLE boggle.participation (
    id_partie integer NOT NULL,
    id_utilisateur integer NOT NULL,
    date_rejoint timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: TABLE participation; Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON TABLE boggle.participation IS 'Joueurs inscrits à chaque partie (association PARTICIPER).';


--
-- Name: partie; Type: TABLE; Schema: boggle; Owner: -
--

CREATE TABLE boggle.partie (
    id_partie integer NOT NULL,
    statut character varying(12) DEFAULT 'en_attente'::character varying NOT NULL,
    date_creation timestamp with time zone DEFAULT now() NOT NULL,
    date_debut timestamp with time zone,
    date_fin timestamp with time zone,
    donnees jsonb NOT NULL,
    id_dictionnaire integer NOT NULL,
    CONSTRAINT ck_partie_commencee_avec_debut CHECK ((((statut)::text <> ALL ((ARRAY['en_cours'::character varying, 'terminee'::character varying])::text[])) OR (date_debut IS NOT NULL))),
    CONSTRAINT ck_partie_debut_apres_creation CHECK ((date_debut >= date_creation)),
    CONSTRAINT ck_partie_donnees_cles CHECK (((jsonb_typeof(donnees) = 'object'::text) AND (donnees ?& ARRAY['version_format'::text, 'config'::text, 'grille'::text, 'joueurs'::text]))),
    CONSTRAINT ck_partie_donnees_grille CHECK (
CASE
    WHEN ((jsonb_typeof((donnees -> 'grille'::text)) = 'array'::text) AND (jsonb_typeof((donnees #> '{config,lignes}'::text[])) = 'number'::text) AND (jsonb_typeof((donnees #> '{config,colonnes}'::text[])) = 'number'::text)) THEN ((((donnees #>> '{config,lignes}'::text[]))::integer >= 1) AND (((donnees #>> '{config,colonnes}'::text[]))::integer >= 1) AND (jsonb_array_length((donnees -> 'grille'::text)) = (((donnees #>> '{config,lignes}'::text[]))::integer * ((donnees #>> '{config,colonnes}'::text[]))::integer)))
    ELSE false
END),
    CONSTRAINT ck_partie_donnees_joueurs_tableau CHECK ((jsonb_typeof((donnees -> 'joueurs'::text)) = 'array'::text)),
    CONSTRAINT ck_partie_en_attente_sans_debut CHECK ((((statut)::text <> 'en_attente'::text) OR (date_debut IS NULL))),
    CONSTRAINT ck_partie_fin_apres_debut CHECK ((date_fin >= date_debut)),
    CONSTRAINT ck_partie_non_finie_sans_fin CHECK ((((statut)::text <> ALL ((ARRAY['en_attente'::character varying, 'en_cours'::character varying])::text[])) OR (date_fin IS NULL))),
    CONSTRAINT ck_partie_statut CHECK (((statut)::text = ANY ((ARRAY['en_attente'::character varying, 'en_cours'::character varying, 'terminee'::character varying, 'annulee'::character varying])::text[]))),
    CONSTRAINT ck_partie_terminee_avec_fin CHECK ((((statut)::text <> 'terminee'::text) OR (date_fin IS NOT NULL)))
);


--
-- Name: TABLE partie; Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON TABLE boggle.partie IS 'Parties de Boggle. Le détail de jeu est stocké en JSONB (consigne L2).';


--
-- Name: COLUMN partie.donnees; Type: COMMENT; Schema: boggle; Owner: -
--

COMMENT ON COLUMN boggle.partie.donnees IS 'Config, grille, solutions, joueurs et propositions, résultat. Format : 01_conception/MCD_MLD.md, section 5.';


--
-- Name: partie_id_partie_seq; Type: SEQUENCE; Schema: boggle; Owner: -
--

CREATE SEQUENCE boggle.partie_id_partie_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: partie_id_partie_seq; Type: SEQUENCE OWNED BY; Schema: boggle; Owner: -
--

ALTER SEQUENCE boggle.partie_id_partie_seq OWNED BY boggle.partie.id_partie;


--
-- Name: php_reinitialisations_mdp; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.php_reinitialisations_mdp (
    id integer NOT NULL,
    utilisateur_id integer NOT NULL,
    jeton_hash character(64) NOT NULL,
    date_expiration timestamp without time zone NOT NULL,
    utilise boolean DEFAULT false NOT NULL,
    date_creation timestamp without time zone DEFAULT now() NOT NULL
);


--
-- Name: php_reinitialisations_mdp_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.php_reinitialisations_mdp_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: php_reinitialisations_mdp_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.php_reinitialisations_mdp_id_seq OWNED BY public.php_reinitialisations_mdp.id;


--
-- Name: php_tentatives_connexion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.php_tentatives_connexion (
    id integer NOT NULL,
    email_hmac character(64) NOT NULL,
    ip_hmac character(64) NOT NULL,
    succes boolean NOT NULL,
    date_tentative timestamp without time zone DEFAULT now() NOT NULL
);


--
-- Name: php_tentatives_connexion_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.php_tentatives_connexion_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: php_tentatives_connexion_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.php_tentatives_connexion_id_seq OWNED BY public.php_tentatives_connexion.id;


--
-- Name: php_utilisateurs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.php_utilisateurs (
    id integer NOT NULL,
    pseudo character varying(30) NOT NULL,
    email character varying(254) NOT NULL,
    mot_de_passe_hash character varying(255) NOT NULL,
    date_creation timestamp without time zone DEFAULT now() NOT NULL,
    est_actif boolean DEFAULT true NOT NULL
);


--
-- Name: php_utilisateurs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.php_utilisateurs_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: php_utilisateurs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.php_utilisateurs_id_seq OWNED BY public.php_utilisateurs.id;


--
-- Name: dictionnaire id_dictionnaire; Type: DEFAULT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.dictionnaire ALTER COLUMN id_dictionnaire SET DEFAULT nextval('boggle.dictionnaire_id_dictionnaire_seq'::regclass);


--
-- Name: partie id_partie; Type: DEFAULT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.partie ALTER COLUMN id_partie SET DEFAULT nextval('boggle.partie_id_partie_seq'::regclass);


--
-- Name: php_reinitialisations_mdp id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_reinitialisations_mdp ALTER COLUMN id SET DEFAULT nextval('public.php_reinitialisations_mdp_id_seq'::regclass);


--
-- Name: php_tentatives_connexion id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_tentatives_connexion ALTER COLUMN id SET DEFAULT nextval('public.php_tentatives_connexion_id_seq'::regclass);


--
-- Name: php_utilisateurs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_utilisateurs ALTER COLUMN id SET DEFAULT nextval('public.php_utilisateurs_id_seq'::regclass);


--
-- Data for Name: dictionnaire; Type: TABLE DATA; Schema: boggle; Owner: -
--

COPY boggle.dictionnaire (id_dictionnaire, code_langue, libelle, version, nb_mots) FROM stdin;
9001	fr	Français (jeu de test)	jeu-test-1	300000
9002	en	Anglais (jeu de test)	jeu-test-1	120000
1	fr	Français (Wiktionnaire)	20261115	1551367
\.


--
-- Data for Name: participation; Type: TABLE DATA; Schema: boggle; Owner: -
--

COPY boggle.participation (id_partie, id_utilisateur, date_rejoint) FROM stdin;
9001	9001	2026-11-02 17:02:00+00
9001	9002	2026-11-02 17:02:00+00
9002	9003	2026-11-03 17:02:00+00
9002	9004	2026-11-03 17:02:00+00
9003	9001	2026-11-04 17:02:00+00
9003	9004	2026-11-04 17:02:00+00
9004	9003	2026-11-05 17:02:00+00
9005	9004	2026-11-06 17:02:00+00
9005	9005	2026-11-06 17:02:00+00
9006	9002	2026-11-07 17:02:00+00
9006	9004	2026-11-07 17:02:00+00
\.


--
-- Data for Name: partie; Type: TABLE DATA; Schema: boggle; Owner: -
--

COPY boggle.partie (id_partie, statut, date_creation, date_debut, date_fin, donnees, id_dictionnaire) FROM stdin;
9001	terminee	2026-11-02 17:00:00+00	2026-11-02 17:05:00+00	2026-11-02 17:08:00+00	{"config": {"lignes": 4, "duree_s": 180, "colonnes": 4, "taille_min_mot": 3, "politique_score": "classique"}, "grille": ["G", "A", "I", "R", "R", "U", "V", "E", "QU", "E", "O", "T", "A", "S", "M", "J"], "joueurs": [{"score": 3, "propositions": [{"mot": "OUI", "t_ms": 10000, "chemin": [10, 5, 2], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "VIRE", "t_ms": 20000, "chemin": [6, 2, 3, 7], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "RIVE", "t_ms": 30000, "chemin": [3, 2, 6, 7], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "TOIT", "t_ms": 40000, "chemin": null, "points": 0, "valide": false, "motif_rejet": "absent_grille"}, {"mot": "VI", "t_ms": 50000, "chemin": [6, 2], "points": 0, "valide": false, "motif_rejet": "trop_court"}], "id_utilisateur": 9001}, {"score": 2, "propositions": [{"mot": "VIE", "t_ms": 10000, "chemin": [6, 2, 7], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "OUI", "t_ms": 20000, "chemin": [10, 5, 2], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "VIE", "t_ms": 30000, "chemin": [6, 2, 7], "points": 0, "valide": false, "motif_rejet": "doublon"}, {"mot": "GAIR", "t_ms": 40000, "chemin": [0, 1, 2, 3], "points": 0, "valide": false, "motif_rejet": "absent_dictionnaire"}], "id_utilisateur": 9002}], "resultat": {"classement": [{"rang": 1, "score": 3, "id_utilisateur": 9001}, {"rang": 2, "score": 2, "id_utilisateur": 9002}]}, "solutions": ["OUI", "VIE", "VIRE", "RIVE", "AIR", "RUE", "QUE"], "version_format": 1}	9001
9002	terminee	2026-11-03 17:00:00+00	2026-11-03 17:05:00+00	2026-11-03 17:07:00+00	{"config": {"lignes": 4, "duree_s": 120, "colonnes": 4, "taille_min_mot": 3, "politique_score": "classique"}, "grille": ["G", "A", "I", "R", "R", "U", "V", "E", "QU", "E", "O", "T", "A", "S", "M", "J"], "joueurs": [{"score": 2, "propositions": [{"mot": "QUE", "t_ms": 10000, "chemin": [8, 9], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "RUE", "t_ms": 20000, "chemin": [4, 5, 9], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "SUR", "t_ms": 30000, "chemin": null, "points": 0, "valide": false, "motif_rejet": "absent_grille"}], "id_utilisateur": 9003}, {"score": 2, "propositions": [{"mot": "AIR", "t_ms": 10000, "chemin": [1, 2, 3], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "OUI", "t_ms": 20000, "chemin": [10, 5, 2], "points": 1, "valide": true, "motif_rejet": null}], "id_utilisateur": 9004}], "resultat": {"classement": [{"rang": 1, "score": 2, "id_utilisateur": 9003}, {"rang": 1, "score": 2, "id_utilisateur": 9004}]}, "solutions": ["OUI", "VIE", "VIRE", "RIVE", "AIR", "RUE", "QUE"], "version_format": 1}	9001
9003	en_cours	2026-11-04 17:00:00+00	2026-11-04 17:05:00+00	\N	{"config": {"lignes": 4, "duree_s": 180, "colonnes": 4, "taille_min_mot": 3, "politique_score": "classique"}, "grille": ["G", "A", "I", "R", "R", "U", "V", "E", "QU", "E", "O", "T", "A", "S", "M", "J"], "joueurs": [{"score": 1, "propositions": [{"mot": "OUI", "t_ms": 10000, "chemin": [10, 5, 2], "points": 1, "valide": true, "motif_rejet": null}], "id_utilisateur": 9001}, {"score": 1, "propositions": [{"mot": "VIE", "t_ms": 10000, "chemin": [6, 2, 7], "points": 1, "valide": true, "motif_rejet": null}], "id_utilisateur": 9004}], "solutions": ["OUI", "VIE", "VIRE", "RIVE", "AIR", "RUE", "QUE"], "version_format": 1}	9001
9004	en_attente	2026-11-05 17:00:00+00	\N	\N	{"config": {"lignes": 4, "duree_s": 180, "colonnes": 4, "taille_min_mot": 3, "politique_score": "classique"}, "grille": ["G", "A", "I", "R", "R", "U", "V", "E", "QU", "E", "O", "T", "A", "S", "M", "J"], "joueurs": [{"score": 0, "propositions": [], "id_utilisateur": 9003}], "solutions": ["OUI", "VIE", "VIRE", "RIVE", "AIR", "RUE", "QUE"], "version_format": 1}	9001
9005	annulee	2026-11-06 17:00:00+00	2026-11-06 17:05:00+00	2026-11-06 17:08:00+00	{"config": {"lignes": 4, "duree_s": 180, "colonnes": 4, "taille_min_mot": 3, "politique_score": "classique"}, "grille": ["G", "A", "I", "R", "R", "U", "V", "E", "QU", "E", "O", "T", "A", "S", "M", "J"], "joueurs": [{"score": 1, "propositions": [{"mot": "OUI", "t_ms": 10000, "chemin": [10, 5, 2], "points": 1, "valide": true, "motif_rejet": null}], "id_utilisateur": 9004}, {"score": 0, "propositions": [{"mot": "ZUT", "t_ms": 10000, "chemin": null, "points": 0, "valide": false, "motif_rejet": "absent_grille"}], "id_utilisateur": 9005}], "solutions": ["OUI", "VIE", "VIRE", "RIVE", "AIR", "RUE", "QUE"], "version_format": 1}	9001
9006	terminee	2026-11-07 17:00:00+00	2026-11-07 17:05:00+00	2026-11-07 17:07:00+00	{"config": {"lignes": 3, "duree_s": 120, "colonnes": 5, "taille_min_mot": 3, "politique_score": "classique"}, "grille": ["C", "A", "T", "S", "E", "R", "O", "D", "E", "N", "B", "U", "N", "I", "T"], "joueurs": [{"score": 4, "propositions": [{"mot": "UNITE", "t_ms": 10000, "chemin": [11, 12, 13, 14, 8], "points": 2, "valide": true, "motif_rejet": null}, {"mot": "CODE", "t_ms": 20000, "chemin": [0, 6, 7, 8], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "DEN", "t_ms": 30000, "chemin": [7, 8, 9], "points": 1, "valide": true, "motif_rejet": null}], "id_utilisateur": 9002}, {"score": 2, "propositions": [{"mot": "CAT", "t_ms": 10000, "chemin": [0, 1, 2], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "BUN", "t_ms": 20000, "chemin": [10, 11, 12], "points": 1, "valide": true, "motif_rejet": null}, {"mot": "ATS", "t_ms": 30000, "chemin": [1, 2, 3], "points": 0, "valide": false, "motif_rejet": "absent_dictionnaire"}, {"mot": "ZIP", "t_ms": 40000, "chemin": null, "points": 0, "valide": false, "motif_rejet": "absent_grille"}], "id_utilisateur": 9004}], "resultat": {"classement": [{"rang": 1, "score": 4, "id_utilisateur": 9002}, {"rang": 2, "score": 2, "id_utilisateur": 9004}]}, "solutions": ["CAT", "CATS", "CODE", "DEN", "BUN", "UNITE"], "version_format": 1}	9002
\.


--
-- Data for Name: php_reinitialisations_mdp; Type: TABLE DATA; Schema: public; Owner: -
--

COPY public.php_reinitialisations_mdp (id, utilisateur_id, jeton_hash, date_expiration, utilise, date_creation) FROM stdin;
\.


--
-- Data for Name: php_tentatives_connexion; Type: TABLE DATA; Schema: public; Owner: -
--

COPY public.php_tentatives_connexion (id, email_hmac, ip_hmac, succes, date_tentative) FROM stdin;
\.


--
-- Data for Name: php_utilisateurs; Type: TABLE DATA; Schema: public; Owner: -
--

COPY public.php_utilisateurs (id, pseudo, email, mot_de_passe_hash, date_creation, est_actif) FROM stdin;
9001	test_karl	test_karl@exemple.fr	hash_factice	2026-11-01 12:00:00	t
9002	test_mamie	test_mamie@exemple.fr	hash_factice	2026-11-01 12:00:00	t
9003	test_lea	test_lea@exemple.fr	hash_factice	2026-11-01 12:00:00	t
9004	test_hugo	test_hugo@exemple.fr	hash_factice	2026-11-01 12:00:00	t
9005	test_inactif	test_inactif@exemple.fr	hash_factice	2026-11-01 12:00:00	f
\.


--
-- Name: dictionnaire_id_dictionnaire_seq; Type: SEQUENCE SET; Schema: boggle; Owner: -
--

SELECT pg_catalog.setval('boggle.dictionnaire_id_dictionnaire_seq', 1, true);


--
-- Name: partie_id_partie_seq; Type: SEQUENCE SET; Schema: boggle; Owner: -
--

SELECT pg_catalog.setval('boggle.partie_id_partie_seq', 18, true);


--
-- Name: php_reinitialisations_mdp_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.php_reinitialisations_mdp_id_seq', 1, false);


--
-- Name: php_tentatives_connexion_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.php_tentatives_connexion_id_seq', 1, false);


--
-- Name: php_utilisateurs_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.php_utilisateurs_id_seq', 1, false);


--
-- Name: dictionnaire pk_dictionnaire; Type: CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.dictionnaire
    ADD CONSTRAINT pk_dictionnaire PRIMARY KEY (id_dictionnaire);


--
-- Name: participation pk_participation; Type: CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.participation
    ADD CONSTRAINT pk_participation PRIMARY KEY (id_partie, id_utilisateur);


--
-- Name: partie pk_partie; Type: CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.partie
    ADD CONSTRAINT pk_partie PRIMARY KEY (id_partie);


--
-- Name: dictionnaire uq_dictionnaire_langue_version; Type: CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.dictionnaire
    ADD CONSTRAINT uq_dictionnaire_langue_version UNIQUE (code_langue, version);


--
-- Name: php_reinitialisations_mdp php_reinitialisations_mdp_jeton_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_reinitialisations_mdp
    ADD CONSTRAINT php_reinitialisations_mdp_jeton_hash_key UNIQUE (jeton_hash);


--
-- Name: php_reinitialisations_mdp php_reinitialisations_mdp_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_reinitialisations_mdp
    ADD CONSTRAINT php_reinitialisations_mdp_pkey PRIMARY KEY (id);


--
-- Name: php_tentatives_connexion php_tentatives_connexion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_tentatives_connexion
    ADD CONSTRAINT php_tentatives_connexion_pkey PRIMARY KEY (id);


--
-- Name: php_utilisateurs php_utilisateurs_email_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_utilisateurs
    ADD CONSTRAINT php_utilisateurs_email_key UNIQUE (email);


--
-- Name: php_utilisateurs php_utilisateurs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_utilisateurs
    ADD CONSTRAINT php_utilisateurs_pkey PRIMARY KEY (id);


--
-- Name: php_utilisateurs php_utilisateurs_pseudo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_utilisateurs
    ADD CONSTRAINT php_utilisateurs_pseudo_key UNIQUE (pseudo);


--
-- Name: ix_participation_utilisateur; Type: INDEX; Schema: boggle; Owner: -
--

CREATE INDEX ix_participation_utilisateur ON boggle.participation USING btree (id_utilisateur);


--
-- Name: ix_partie_donnees_gin_path; Type: INDEX; Schema: boggle; Owner: -
--

CREATE INDEX ix_partie_donnees_gin_path ON boggle.partie USING gin (donnees jsonb_path_ops);


--
-- Name: ix_partie_grille_gin; Type: INDEX; Schema: boggle; Owner: -
--

CREATE INDEX ix_partie_grille_gin ON boggle.partie USING gin (((donnees -> 'grille'::text)));


--
-- Name: ix_partie_joueurs_gin_path; Type: INDEX; Schema: boggle; Owner: -
--

CREATE INDEX ix_partie_joueurs_gin_path ON boggle.partie USING gin (((donnees -> 'joueurs'::text)) jsonb_path_ops);


--
-- Name: ix_partie_meilleur_score; Type: INDEX; Schema: boggle; Owner: -
--

CREATE INDEX ix_partie_meilleur_score ON boggle.partie USING btree ((((donnees #>> '{resultat,classement,0,score}'::text[]))::integer));


--
-- Name: ix_partie_statut_date_fin; Type: INDEX; Schema: boggle; Owner: -
--

CREATE INDEX ix_partie_statut_date_fin ON boggle.partie USING btree (statut, date_fin);


--
-- Name: idx_tentatives_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tentatives_email ON public.php_tentatives_connexion USING btree (email_hmac, date_tentative);


--
-- Name: idx_tentatives_ip; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tentatives_ip ON public.php_tentatives_connexion USING btree (ip_hmac, date_tentative);


--
-- Name: idx_utilisateurs_pseudo_minuscule; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX idx_utilisateurs_pseudo_minuscule ON public.php_utilisateurs USING btree (lower((pseudo)::text));


--
-- Name: participation fk_participation_partie; Type: FK CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.participation
    ADD CONSTRAINT fk_participation_partie FOREIGN KEY (id_partie) REFERENCES boggle.partie(id_partie) ON DELETE CASCADE;


--
-- Name: participation fk_participation_utilisateur; Type: FK CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.participation
    ADD CONSTRAINT fk_participation_utilisateur FOREIGN KEY (id_utilisateur) REFERENCES public.php_utilisateurs(id) ON DELETE RESTRICT;


--
-- Name: partie fk_partie_dictionnaire; Type: FK CONSTRAINT; Schema: boggle; Owner: -
--

ALTER TABLE ONLY boggle.partie
    ADD CONSTRAINT fk_partie_dictionnaire FOREIGN KEY (id_dictionnaire) REFERENCES boggle.dictionnaire(id_dictionnaire) ON DELETE RESTRICT;


--
-- Name: php_reinitialisations_mdp php_reinitialisations_mdp_utilisateur_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.php_reinitialisations_mdp
    ADD CONSTRAINT php_reinitialisations_mdp_utilisateur_id_fkey FOREIGN KEY (utilisateur_id) REFERENCES public.php_utilisateurs(id) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--

\unrestrict pn8wwI1EhEzcGmetVUHBqgE0t6fBhsIeatDNY4q7wzqCvmEmpuQ0tUr2KrbblNE

