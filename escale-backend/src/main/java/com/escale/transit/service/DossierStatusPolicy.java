package com.escale.transit.service;

import static com.escale.transit.enums.DossierStatus.BLOCKED;
import static com.escale.transit.enums.DossierStatus.CANCELLED;
import static com.escale.transit.enums.DossierStatus.CLOSED;
import static com.escale.transit.enums.DossierStatus.COMPLETED;
import static com.escale.transit.enums.DossierStatus.DRAFT;
import static com.escale.transit.enums.DossierStatus.IN_PROGRESS;
import static com.escale.transit.enums.DossierStatus.OPEN;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.escale.transit.enums.DossierStatus;

/**
 * Point unique de vérité sur le cycle de vie d'un dossier.
 *
 * <pre>
 *   DRAFT ──► OPEN ──► IN_PROGRESS ──► COMPLETED ──► CLOSED
 *                          ▲   │            │
 *                          │   ▼            └──► IN_PROGRESS (réouverture, motif)
 *                        BLOCKED (motif)
 *   DRAFT, OPEN, IN_PROGRESS, BLOCKED ──► CANCELLED (motif)
 * </pre>
 * CLOSED et CANCELLED sont terminaux.
 */
public final class DossierStatusPolicy {

    private static final Map<DossierStatus, Set<DossierStatus>> ALLOWED = new EnumMap<>(DossierStatus.class);

    static {
        ALLOWED.put(DRAFT, EnumSet.of(OPEN, CANCELLED));
        ALLOWED.put(OPEN, EnumSet.of(IN_PROGRESS, CANCELLED));
        ALLOWED.put(IN_PROGRESS, EnumSet.of(BLOCKED, COMPLETED, CANCELLED));
        ALLOWED.put(BLOCKED, EnumSet.of(IN_PROGRESS, CANCELLED));
        ALLOWED.put(COMPLETED, EnumSet.of(CLOSED, IN_PROGRESS));
        ALLOWED.put(CLOSED, EnumSet.noneOf(DossierStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(DossierStatus.class));
    }

    private DossierStatusPolicy() {
    }

    public static boolean isAllowed(DossierStatus from, DossierStatus to) {
        return ALLOWED.get(from).contains(to);
    }

    public static Set<DossierStatus> allowedFrom(DossierStatus from) {
        Set<DossierStatus> allowed = ALLOWED.get(from);
        return allowed.isEmpty() ? EnumSet.noneOf(DossierStatus.class) : EnumSet.copyOf(allowed);
    }

    /** Blocage, annulation et réouverture doivent être justifiés (traçabilité). */
    public static boolean requiresReason(DossierStatus from, DossierStatus to) {
        return to == BLOCKED || to == CANCELLED || isReopening(from, to);
    }

    /**
     * Transitions réservées aux responsables (permission TRANSIT_DOSSIER_CLOSE) :
     * elles mettent fin au dossier ou reviennent sur sa fin.
     */
    public static boolean requiresClosePermission(DossierStatus from, DossierStatus to) {
        return to == CLOSED || to == CANCELLED || isReopening(from, to);
    }

    private static boolean isReopening(DossierStatus from, DossierStatus to) {
        return from == COMPLETED && to == IN_PROGRESS;
    }
}
