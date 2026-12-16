package com.escale.permission;

/**
 * Catalogue des permissions vérifiées par le code. Chaque constante existe en base
 * (table {@code permission}, alimentée par migration) ; un test d'intégration le garantit.
 *
 * <p>Usage : {@code @PreAuthorize("hasAuthority('" + Permissions.USER_READ + "')")}.
 */
public final class Permissions {

    public static final String USER_READ = "USER_READ";
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_UPDATE = "USER_UPDATE";
    public static final String USER_ACTIVATION = "USER_ACTIVATION";
    public static final String USER_RESET_PASSWORD = "USER_RESET_PASSWORD";
    public static final String USER_ASSIGN_ROLES = "USER_ASSIGN_ROLES";
    public static final String ROLE_READ = "ROLE_READ";
    public static final String ROLE_MANAGE = "ROLE_MANAGE";

    public static final String CLIENT_READ = "CLIENT_READ";
    public static final String CLIENT_CREATE = "CLIENT_CREATE";
    public static final String CLIENT_UPDATE = "CLIENT_UPDATE";
    public static final String CLIENT_ACTIVATION = "CLIENT_ACTIVATION";

    public static final String TRANSIT_DOSSIER_READ = "TRANSIT_DOSSIER_READ";
    public static final String TRANSIT_DOSSIER_CREATE = "TRANSIT_DOSSIER_CREATE";
    public static final String TRANSIT_DOSSIER_UPDATE = "TRANSIT_DOSSIER_UPDATE";
    public static final String TRANSIT_DOSSIER_CLOSE = "TRANSIT_DOSSIER_CLOSE";
    public static final String TRANSIT_DOSSIER_ARCHIVE = "TRANSIT_DOSSIER_ARCHIVE";
    public static final String TRANSIT_DOSSIER_ASSIGN = "TRANSIT_DOSSIER_ASSIGN";
    public static final String TRANSIT_FEE_MANAGE = "TRANSIT_FEE_MANAGE";
    public static final String TRANSIT_FREE_TIME_MANAGE = "TRANSIT_FREE_TIME_MANAGE";

    private Permissions() {
    }
}
