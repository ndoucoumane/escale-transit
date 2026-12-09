package com.escale.client.specification;

import com.escale.client.enums.ClientStatus;
import com.escale.client.enums.ClientType;

/**
 * Critères de recherche des clients (tous facultatifs, combinés en ET).
 *
 * @param query texte recherché dans le code, la raison sociale, le NINEA, le NIF et l'email
 */
public record ClientSearchCriteria(String query, ClientType clientType, ClientStatus status, String city,
                                   String countryCode) {
}
