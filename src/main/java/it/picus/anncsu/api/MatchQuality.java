package it.picus.anncsu.api;

/** How the street name typed by the user was matched. Only the first three auto-resolve. */
public enum MatchQuality {
    EXACT,
    /** Same name after removing accents, punctuation, apostrophes and abbreviations. */
    NORMALIZED,
    /** The user omitted the street type ("Roma" for "VIA ROMA") and exactly one street matches. */
    TYPE_OMITTED,
    /** Only partial overlap: never auto-resolved by name alone, offered as a suggestion. */
    PARTIAL,
    /** Chosen despite a spelling difference (typo, initial for a given name): always reported as approximate. */
    FUZZY
}
