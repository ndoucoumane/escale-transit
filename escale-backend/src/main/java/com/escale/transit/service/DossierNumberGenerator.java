package com.escale.transit.service;

import java.time.Clock;
import java.time.ZoneId;

import com.escale.transit.repository.TransitDossierRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Numéros de dossier {@code ESC-<année>-<rang sur 5 chiffres>}, attribués par le serveur.
 * L'année est celle du fuseau métier configuré (Dakar par défaut, UTC+0 sans heure d'été) ;
 * le rang repart à 1 chaque année.
 */
@Component
public class DossierNumberGenerator {

    static final String FORMAT = "ESC-%d-%05d";

    private final TransitDossierRepository repository;
    private final Clock clock;
    private final ZoneId businessZone;

    public DossierNumberGenerator(TransitDossierRepository repository, Clock clock, ZoneId businessZone) {
        this.repository = repository;
        this.clock = clock;
        this.businessZone = businessZone;
    }

    /** Doit s'exécuter dans la transaction de création du dossier (sans trou en cas d'échec). */
    @Transactional(propagation = Propagation.MANDATORY)
    public String next() {
        int year = clock.instant().atZone(businessZone).getYear();
        return FORMAT.formatted(year, repository.nextNumberForYear(year));
    }
}
