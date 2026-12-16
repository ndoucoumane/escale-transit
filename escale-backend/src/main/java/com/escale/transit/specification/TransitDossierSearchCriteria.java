package com.escale.transit.specification;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;

/**
 * Critères de recherche des dossiers (tous facultatifs, combinés en ET ; bornes de dates incluses).
 *
 * @param dossierNumber      fragment du numéro (ex. « 2026-0004 »)
 * @param declarationNumber  fragment d'un numéro de déclaration en douane du dossier
 * @param blNumber           fragment d'un numéro de BL du dossier
 * @param awbNumber          fragment d'un numéro de LTA du dossier
 * @param containerNumber    fragment d'un numéro de conteneur rattaché au dossier
 * @param statuses           un ou plusieurs statuts (OU entre eux)
 * @param assignedUserId     agent ayant une affectation active sur le dossier (principal ou en appui)
 * @param createdFrom   date de création minimale, dans le fuseau métier
 * @param deliveryFrom  période de livraison : date réelle si connue, sinon date prévue
 * @param archived      false (défaut de la recherche générale) : dossiers non archivés ; null : tous
 */
public record TransitDossierSearchCriteria(
        String dossierNumber,
        String declarationNumber,
        String blNumber,
        String awbNumber,
        String containerNumber,
        UUID clientId,
        DossierType dossierType,
        TransportMode transportMode,
        Set<DossierStatus> statuses,
        UUID assignedUserId,
        LocalDate createdFrom,
        LocalDate createdTo,
        LocalDate arrivalFrom,
        LocalDate arrivalTo,
        LocalDate deliveryFrom,
        LocalDate deliveryTo,
        Boolean archived) {

    public TransitDossierSearchCriteria withClient(UUID client) {
        return new TransitDossierSearchCriteria(dossierNumber, declarationNumber, blNumber, awbNumber, containerNumber, client,
                dossierType, transportMode, statuses,
                assignedUserId, createdFrom, createdTo, arrivalFrom, arrivalTo, deliveryFrom, deliveryTo, archived);
    }
}
