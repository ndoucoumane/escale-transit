package com.escale.client.mapper;

import java.util.UUID;

import com.escale.client.dto.response.ClientContactResponse;
import com.escale.client.dto.response.ClientResponse;
import com.escale.client.dto.response.ClientSummaryResponse;
import com.escale.client.entity.Client;
import com.escale.client.entity.ClientContact;

public final class ClientMapper {

    private ClientMapper() {
    }

    public static ClientResponse toResponse(Client client) {
        return new ClientResponse(
                client.getId(),
                client.getCode(),
                client.getCompanyName(),
                client.getClientType(),
                client.getNinea(),
                client.getNif(),
                client.getEmail(),
                client.getPhone(),
                client.getAddress(),
                client.getCity(),
                client.getCountryCode(),
                client.getStatus(),
                client.getNotes(),
                client.getVersion(),
                client.getCreatedAt(),
                client.getUpdatedAt());
    }

    public static ClientSummaryResponse toSummary(Client client) {
        return new ClientSummaryResponse(client.getId(), client.getCode(), client.getCompanyName(), client.getStatus());
    }

    /** {@code clientId} est fourni par l'appelant : accéder à {@code contact.getClient()} chargerait le client. */
    public static ClientContactResponse toResponse(ClientContact contact, UUID clientId) {
        return new ClientContactResponse(
                contact.getId(),
                clientId,
                contact.getFirstName(),
                contact.getLastName(),
                contact.getJobTitle(),
                contact.getEmail(),
                contact.getPhone(),
                contact.isPrimary(),
                contact.getCreatedAt(),
                contact.getUpdatedAt());
    }
}
