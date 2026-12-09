package com.escale.common.util;

import java.util.Locale;

/** Motifs SQL LIKE construits à partir d'une saisie utilisateur (caractères spéciaux neutralisés). */
public final class LikePatterns {

    /** Caractère d'échappement à passer à {@code CriteriaBuilder.like(..., ESCAPE)}. */
    public static final char ESCAPE = '\\';

    private LikePatterns() {
    }

    /** « contient », insensible à la casse : à comparer à une expression passée en minuscules. */
    public static String containsIgnoreCase(String value) {
        String escaped = value.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
