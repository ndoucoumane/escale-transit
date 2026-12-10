package com.escale.transit;

import com.escale.client.entity.Client;
import com.escale.client.enums.ClientType;
import com.escale.transit.entity.TransitDossier;
import com.escale.transit.enums.DossierPriority;
import com.escale.transit.enums.DossierStatus;
import com.escale.transit.enums.DossierType;
import com.escale.transit.enums.TransportMode;
import org.springframework.test.util.ReflectionTestUtils;

/** Dossiers construits hors JPA pour les tests unitaires du module transit. */
final class TransitTestFixtures {

    private TransitTestFixtures() {
    }

    static TransitDossier dossier(DossierStatus status) {
        Client client = Client.create("CLI-00001", new Client.ClientDetails("Dakar Import", ClientType.COMPANY,
                null, null, null, null, null, null, "SN", null));
        TransitDossier dossier = TransitDossier.create("ESC-2026-00001", client, new TransitDossier.DossierDetails(
                DossierType.IMPORT, TransportMode.MARITIME, null, "Objet", null, null, null, null, null, null,
                null, null, null, null, null), DossierPriority.NORMAL);
        ReflectionTestUtils.setField(dossier, "status", status);
        ReflectionTestUtils.setField(dossier, "version", 1L);
        return dossier;
    }
}
