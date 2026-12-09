package com.escale.user.specification;

/**
 * Critères de recherche des utilisateurs (tous facultatifs).
 *
 * @param query    texte recherché dans l'email, le prénom et le nom (insensible à la casse)
 * @param enabled  filtre sur l'état actif / désactivé
 * @param roleCode utilisateurs détenant ce rôle
 */
public record UserSearchCriteria(String query, Boolean enabled, String roleCode) {
}
