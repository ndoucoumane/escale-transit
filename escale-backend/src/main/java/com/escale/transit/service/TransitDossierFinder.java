package com.escale.transit.service;

import java.util.UUID;

import com.escale.common.exception.ResourceNotFoundException;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.repository.TransitDossierRepository;
import org.springframework.stereotype.Component;

/**
 * Accès commun au dossier pour les services des éléments rattachés (déclarations, BL, conteneurs,
 * affectations) : une seule règle « dossier modifiable » pour tout le module.
 */
@Component
public class TransitDossierFinder {

    private final TransitDossierRepository repository;

    public TransitDossierFinder(TransitDossierRepository repository) {
        this.repository = repository;
    }

    public TransitDossier require(UUID dossierId) {
        return repository.findWithRelationsById(dossierId)
                .orElseThrow(() -> ResourceNotFoundException.of("Dossier", dossierId));
    }

    /** Dossier existant, ni clôturé, ni annulé, ni archivé (sinon 409 DOSSIER_NOT_EDITABLE). */
    public TransitDossier requireEditable(UUID dossierId) {
        TransitDossier dossier = require(dossierId);
        dossier.assertEditable();
        return dossier;
    }
}
