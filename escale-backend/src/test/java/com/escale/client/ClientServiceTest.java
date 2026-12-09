package com.escale.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import com.escale.client.dto.request.CreateClientRequest;
import com.escale.client.dto.request.UpdateClientRequest;
import com.escale.client.dto.response.ClientResponse;
import com.escale.client.entity.Client;
import com.escale.client.enums.ClientStatus;
import com.escale.client.enums.ClientType;
import com.escale.client.repository.ClientRepository;
import com.escale.client.service.ClientService;
import com.escale.common.exception.ConcurrentModificationException;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ClientServiceTest {

    private final ClientRepository repository = mock(ClientRepository.class);
    private final ClientService service = new ClientService(repository);

    @BeforeEach
    void setUp() {
        when(repository.save(any(Client.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createAssignsServerCodeAndNormalizesInput() {
        when(repository.nextCodeNumber()).thenReturn(42L);

        ClientResponse client = service.create(new CreateClientRequest("  Société   Dakar  Import ", ClientType.COMPANY,
                "0012345 2G3", "nif-12.345", " Contact@SDI.SN ", " +221 33 800 00 00 ", null, " Dakar ", "sn", null));

        assertThat(client.code()).isEqualTo("CLI-00042");
        assertThat(client.companyName()).isEqualTo("Société Dakar Import");
        assertThat(client.ninea()).isEqualTo("00123452G3");
        assertThat(client.nif()).isEqualTo("NIF12345");
        assertThat(client.email()).isEqualTo("contact@sdi.sn");
        assertThat(client.phone()).isEqualTo("+221 33 800 00 00");
        assertThat(client.city()).isEqualTo("Dakar");
        assertThat(client.countryCode()).isEqualTo("SN");
        assertThat(client.status()).isEqualTo(ClientStatus.ACTIVE);
    }

    @Test
    void createRejectsDuplicateNineaAndNif() {
        when(repository.existsByNinea("00123452G3")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request("0012345-2G3", null)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("NINEA");

        when(repository.existsByNif("NIF12345")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request(null, "NIF 12345")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("NIF");
        verify(repository, never()).save(any());
    }

    @Test
    void createRejectsInvalidIdentifiersAndUnknownCountry() {
        assertThatThrownBy(() -> service.create(request("12", null)))
                .isInstanceOf(ValidationException.class)
                .extracting(ex -> ((ValidationException) ex).getViolations().get(0).field()).isEqualTo("ninea");
        assertThatThrownBy(() -> service.create(new CreateClientRequest("A", ClientType.COMPANY, null, null, null,
                null, null, null, "XX", null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("XX");
    }

    @Test
    void updateRequiresCurrentVersion() {
        Client client = existingClient();
        when(repository.findById(client.getId())).thenReturn(Optional.of(client));

        assertThatThrownBy(() -> service.update(client.getId(), update(client, 0L)))
                .isInstanceOf(ConcurrentModificationException.class);

        ClientResponse updated = service.update(client.getId(), update(client, 3L));
        assertThat(updated.companyName()).isEqualTo("Nouveau Nom");
    }

    @Test
    void updateAllowsKeepingOwnNineaButNotTakingAnother() {
        Client client = existingClient();
        when(repository.findById(client.getId())).thenReturn(Optional.of(client));
        when(repository.existsByNineaAndIdNot("NINEA99999", client.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.update(client.getId(), new UpdateClientRequest("Nouveau Nom", ClientType.COMPANY,
                "NINEA99999", null, null, null, null, null, "SN", null, 3L)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void activationIsIdempotent() {
        Client client = existingClient();
        when(repository.findById(client.getId())).thenReturn(Optional.of(client));

        assertThat(service.deactivate(client.getId()).status()).isEqualTo(ClientStatus.INACTIVE);
        assertThat(service.deactivate(client.getId()).status()).isEqualTo(ClientStatus.INACTIVE);
        assertThat(service.activate(client.getId()).status()).isEqualTo(ClientStatus.ACTIVE);
    }

    @Test
    void unknownClientIsNotFound() {
        when(repository.findById(any())).thenReturn(Optional.empty());
        when(repository.findByCode("CLI-99999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getByCode(" cli-99999 ")).isInstanceOf(ResourceNotFoundException.class);
    }

    private static CreateClientRequest request(String ninea, String nif) {
        return new CreateClientRequest("Société", ClientType.COMPANY, ninea, nif, null, null, null, null, "SN", null);
    }

    private static UpdateClientRequest update(Client client, Long version) {
        return new UpdateClientRequest("Nouveau Nom", ClientType.COMPANY, client.getNinea(), null, null, null, null,
                null, "SN", null, version);
    }

    private static Client existingClient() {
        Client client = Client.create("CLI-00001", new Client.ClientDetails("Ancien Nom", ClientType.COMPANY,
                "NINEA12345", null, null, null, null, null, "SN", null));
        ReflectionTestUtils.setField(client, "version", 3L);
        return client;
    }
}
