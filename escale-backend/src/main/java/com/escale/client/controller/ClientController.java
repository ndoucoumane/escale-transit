package com.escale.client.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.escale.client.dto.request.ClientContactRequest;
import com.escale.client.dto.request.CreateClientRequest;
import com.escale.client.dto.request.UpdateClientRequest;
import com.escale.client.dto.response.ClientContactResponse;
import com.escale.client.dto.response.ClientResponse;
import com.escale.client.enums.ClientStatus;
import com.escale.client.enums.ClientType;
import com.escale.client.service.ClientContactService;
import com.escale.client.service.ClientService;
import com.escale.client.specification.ClientSearchCriteria;
import com.escale.common.pagination.PageResponse;
import com.escale.common.response.ApiResponse;
import com.escale.permission.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Clients", description = "Référentiel clients et contacts. Un client n'est jamais supprimé : il est désactivé.")
@RestController
@RequestMapping("/api/v1/clients")
public class ClientController {

    private final ClientService clientService;
    private final ClientContactService contactService;

    public ClientController(ClientService clientService, ClientContactService contactService) {
        this.clientService = clientService;
        this.contactService = contactService;
    }

    // ---------------------------------------------------------------- clients

    @Operation(summary = "Rechercher des clients",
            description = "Liste paginée. Tri autorisé sur : code, companyName, clientType, status, city, countryCode, createdAt, updatedAt. Requiert CLIENT_READ.")
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_READ + "')")
    public ApiResponse<PageResponse<ClientResponse>> search(
            @Parameter(description = "Texte recherché dans le code, la raison sociale, le NINEA, le NIF et l'email")
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) ClientType clientType,
            @RequestParam(required = false) ClientStatus status,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String countryCode,
            @ParameterObject @PageableDefault(size = 20, sort = "companyName") Pageable pageable) {
        return ApiResponse.success(clientService.search(
                new ClientSearchCriteria(query, clientType, status, city, countryCode), pageable));
    }

    @Operation(summary = "Consulter un client", description = "Requiert CLIENT_READ.")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_READ + "')")
    public ApiResponse<ClientResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(clientService.get(id));
    }

    @Operation(summary = "Consulter un client par son code", description = "Ex. CLI-00042. Requiert CLIENT_READ.")
    @GetMapping("/code/{code}")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_READ + "')")
    public ApiResponse<ClientResponse> getByCode(@PathVariable String code) {
        return ApiResponse.success(clientService.getByCode(code));
    }

    @Operation(summary = "Créer un client",
            description = "Le code est attribué par le serveur. 409 si le NINEA ou le NIF existe déjà. Requiert CLIENT_CREATE.")
    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_CREATE + "')")
    public ResponseEntity<ApiResponse<ClientResponse>> create(@Valid @RequestBody CreateClientRequest request) {
        ClientResponse client = clientService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/clients/" + client.id()))
                .body(ApiResponse.success("Client créé avec succès", client));
    }

    @Operation(summary = "Modifier un client",
            description = "Exige la version lue : 409 CONCURRENT_MODIFICATION si le client a été modifié entre-temps. Requiert CLIENT_UPDATE.")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_UPDATE + "')")
    public ApiResponse<ClientResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateClientRequest request) {
        return ApiResponse.success("Client modifié avec succès", clientService.update(id, request));
    }

    @Operation(summary = "Activer un client", description = "Idempotent. Requiert CLIENT_ACTIVATION.")
    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_ACTIVATION + "')")
    public ApiResponse<ClientResponse> activate(@PathVariable UUID id) {
        return ApiResponse.success("Client activé", clientService.activate(id));
    }

    @Operation(summary = "Désactiver un client",
            description = "Idempotent. Le client reste consultable mais ne peut plus recevoir de nouveaux dossiers. Requiert CLIENT_ACTIVATION.")
    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_ACTIVATION + "')")
    public ApiResponse<ClientResponse> deactivate(@PathVariable UUID id) {
        return ApiResponse.success("Client désactivé", clientService.deactivate(id));
    }

    // ---------------------------------------------------------------- contacts

    @Operation(summary = "Lister les contacts d'un client",
            description = "Contact principal en premier. Volume borné, non paginé. Requiert CLIENT_READ.")
    @GetMapping("/{clientId}/contacts")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_READ + "')")
    public ApiResponse<List<ClientContactResponse>> listContacts(@PathVariable UUID clientId) {
        return ApiResponse.success(contactService.list(clientId));
    }

    @Operation(summary = "Ajouter un contact", description = "Email ou téléphone obligatoire. Requiert CLIENT_UPDATE.")
    @PostMapping("/{clientId}/contacts")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_UPDATE + "')")
    public ResponseEntity<ApiResponse<ClientContactResponse>> addContact(@PathVariable UUID clientId,
                                                                         @Valid @RequestBody ClientContactRequest request) {
        ClientContactResponse contact = contactService.add(clientId, request);
        return ResponseEntity.created(URI.create("/api/v1/clients/%s/contacts/%s".formatted(clientId, contact.id())))
                .body(ApiResponse.success("Contact ajouté", contact));
    }

    @Operation(summary = "Modifier un contact", description = "Requiert CLIENT_UPDATE.")
    @PutMapping("/{clientId}/contacts/{contactId}")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_UPDATE + "')")
    public ApiResponse<ClientContactResponse> updateContact(@PathVariable UUID clientId, @PathVariable UUID contactId,
                                                            @Valid @RequestBody ClientContactRequest request) {
        return ApiResponse.success("Contact modifié", contactService.update(clientId, contactId, request));
    }

    @Operation(summary = "Supprimer un contact", description = "Requiert CLIENT_UPDATE.")
    @DeleteMapping("/{clientId}/contacts/{contactId}")
    @PreAuthorize("hasAuthority('" + Permissions.CLIENT_UPDATE + "')")
    public ResponseEntity<Void> deleteContact(@PathVariable UUID clientId, @PathVariable UUID contactId) {
        contactService.delete(clientId, contactId);
        return ResponseEntity.noContent().build();
    }
}
