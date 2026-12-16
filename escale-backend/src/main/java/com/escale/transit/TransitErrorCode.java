package com.escale.transit;

import com.escale.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum TransitErrorCode implements ErrorCode {

    /** Transition de statut non prévue par le cycle de vie. */
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT),
    /** Dossier clôturé, annulé ou archivé : plus modifiable. */
    DOSSIER_NOT_EDITABLE(HttpStatus.CONFLICT),
    /** Seuls les dossiers clôturés ou annulés peuvent être archivés. */
    DOSSIER_NOT_ARCHIVABLE(HttpStatus.CONFLICT),
    /** Un client désactivé ne peut pas recevoir de nouveau dossier. */
    CLIENT_INACTIVE(HttpStatus.UNPROCESSABLE_ENTITY),
    /** Une déclaration déposée auprès de la douane ne se supprime pas : elle s'annule. */
    DECLARATION_NOT_DELETABLE(HttpStatus.CONFLICT),
    /** Un frais réglé ne se supprime pas : il doit d'abord repasser « à payer ». */
    FEE_NOT_DELETABLE(HttpStatus.CONFLICT),
    /** Renvoi ou resoumission impossible dans l'état de traitement de la facture BAD / BSC. */
    BAD_RETURN_NOT_ALLOWED(HttpStatus.CONFLICT),
    /** Nombre maximal de pièces jointes atteint pour l'élément. */
    ATTACHMENT_LIMIT_REACHED(HttpStatus.CONFLICT),
    /** Le conteneur est déjà rattaché à un autre dossier en cours. */
    CONTAINER_IN_USE(HttpStatus.CONFLICT),
    /** Les caractéristiques fournies contredisent celles du conteneur déjà enregistré. */
    CONTAINER_MISMATCH(HttpStatus.CONFLICT);

    private final HttpStatus status;

    TransitErrorCode(HttpStatus status) {
        this.status = status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }
}
