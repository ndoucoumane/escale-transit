package com.escale.client.service;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.escale.client.dto.request.CreateClientRequest;
import com.escale.client.dto.request.UpdateClientRequest;
import com.escale.client.dto.response.ClientResponse;
import com.escale.client.entity.Client;
import com.escale.client.entity.Client.ClientDetails;
import com.escale.client.enums.ClientType;
import com.escale.client.mapper.ClientMapper;
import com.escale.client.repository.ClientRepository;
import com.escale.client.specification.ClientSearchCriteria;
import com.escale.client.specification.ClientSpecifications;
import com.escale.common.exception.DuplicateResourceException;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.pagination.PageResponse;
import com.escale.common.pagination.SortableFields;
import com.escale.common.persistence.OptimisticVersion;
import com.escale.common.util.TextNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Référentiel clients. Règles :
 * <ul>
 *   <li>le code (CLI-00001) est attribué par le serveur via une séquence PostgreSQL ;</li>
 *   <li>NINEA et NIF sont normalisés et uniques lorsqu'ils sont renseignés ;</li>
 *   <li>un client n'est jamais supprimé, seulement désactivé ;</li>
 *   <li>une modification exige la version lue (pas d'écrasement silencieux entre agents).</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class ClientService {

    public static final Set<String> SORTABLE_FIELDS = Set.of(
            "code", "companyName", "clientType", "status", "city", "countryCode", "createdAt", "updatedAt");

    static final String CODE_FORMAT = "CLI-%05d";
    private static final Pattern FISCAL_IDENTIFIER = Pattern.compile("^[A-Z0-9]{5,20}$");
    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Logger log = LoggerFactory.getLogger(ClientService.class);

    private final ClientRepository clientRepository;

    public ClientService(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    // ---------------------------------------------------------------- consultation

    public ClientResponse get(UUID id) {
        return ClientMapper.toResponse(findClient(id));
    }

    public ClientResponse getByCode(String code) {
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return clientRepository.findByCode(normalized)
                .map(ClientMapper::toResponse)
                .orElseThrow(() -> ResourceNotFoundException.of("Client", normalized));
    }

    public PageResponse<ClientResponse> search(ClientSearchCriteria criteria, Pageable pageable) {
        return PageResponse.from(
                clientRepository.findAll(ClientSpecifications.matching(criteria),
                        SortableFields.restrict(pageable, SORTABLE_FIELDS)),
                ClientMapper::toResponse);
    }

    // ---------------------------------------------------------------- écriture

    @Transactional
    public ClientResponse create(CreateClientRequest request) {
        ClientDetails details = normalize(request.companyName(), request.clientType(), request.ninea(), request.nif(),
                request.email(), request.phone(), request.address(), request.city(), request.countryCode(),
                request.notes());
        assertFiscalIdentifiersAvailable(details, null);

        String code = CODE_FORMAT.formatted(clientRepository.nextCodeNumber());
        Client client = clientRepository.save(Client.create(code, details));
        log.info("Client {} créé ({})", client.getCode(), client.getId());
        return ClientMapper.toResponse(client);
    }

    @Transactional
    public ClientResponse update(UUID id, UpdateClientRequest request) {
        Client client = findClient(id);
        OptimisticVersion.check(client, request.version(), "Le client " + client.getCode());
        ClientDetails details = normalize(request.companyName(), request.clientType(), request.ninea(), request.nif(),
                request.email(), request.phone(), request.address(), request.city(), request.countryCode(),
                request.notes());
        assertFiscalIdentifiersAvailable(details, id);

        client.update(details);
        clientRepository.flush(); // version et date de modification à jour dans la réponse
        log.info("Client {} modifié", client.getCode());
        return ClientMapper.toResponse(client);
    }

    @Transactional
    public ClientResponse activate(UUID id) {
        Client client = findClient(id);
        if (!client.isActive()) {
            client.activate();
            clientRepository.flush();
            log.info("Client {} activé", client.getCode());
        }
        return ClientMapper.toResponse(client);
    }

    /** Le client reste consultable avec son historique ; il ne pourra plus recevoir de nouveaux dossiers. */
    @Transactional
    public ClientResponse deactivate(UUID id) {
        Client client = findClient(id);
        if (client.isActive()) {
            client.deactivate();
            clientRepository.flush();
            log.info("Client {} désactivé", client.getCode());
        }
        return ClientMapper.toResponse(client);
    }

    // ---------------------------------------------------------------- règles

    private ClientDetails normalize(String companyName, ClientType clientType, String ninea, String nif, String email,
                                    String phone, String address, String city, String countryCode, String notes) {
        String normalizedCountry = countryCode.trim().toUpperCase(Locale.ROOT);
        if (!ISO_COUNTRIES.contains(normalizedCountry)) {
            throw ValidationException.ofField("countryCode", "Code pays ISO inconnu : " + normalizedCountry);
        }
        return new ClientDetails(
                TextNormalizer.collapseWhitespace(companyName),
                clientType,
                fiscalIdentifier(ninea, "ninea", "NINEA"),
                fiscalIdentifier(nif, "nif", "NIF"),
                TextNormalizer.lowerCaseOrNull(email),
                TextNormalizer.trimToNull(phone),
                TextNormalizer.collapseWhitespace(address),
                TextNormalizer.collapseWhitespace(city),
                normalizedCountry,
                TextNormalizer.trimToNull(notes));
    }

    private static String fiscalIdentifier(String value, String field, String label) {
        String normalized = TextNormalizer.identifierOrNull(value);
        if (normalized != null && !FISCAL_IDENTIFIER.matcher(normalized).matches()) {
            throw ValidationException.ofField(field,
                    "%s invalide : 5 à 20 lettres ou chiffres attendus (séparateurs ignorés).".formatted(label));
        }
        return normalized;
    }

    private void assertFiscalIdentifiersAvailable(ClientDetails details, UUID excludedId) {
        if (details.ninea() != null && (excludedId == null
                ? clientRepository.existsByNinea(details.ninea())
                : clientRepository.existsByNineaAndIdNot(details.ninea(), excludedId))) {
            throw new DuplicateResourceException("Un client avec le NINEA %s existe déjà.".formatted(details.ninea()));
        }
        if (details.nif() != null && (excludedId == null
                ? clientRepository.existsByNif(details.nif())
                : clientRepository.existsByNifAndIdNot(details.nif(), excludedId))) {
            throw new DuplicateResourceException("Un client avec le NIF %s existe déjà.".formatted(details.nif()));
        }
    }

    private Client findClient(UUID id) {
        return clientRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Client", id));
    }
}
