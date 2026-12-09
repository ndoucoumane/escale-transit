package com.escale.client.service;

import java.util.List;
import java.util.UUID;

import com.escale.client.dto.request.ClientContactRequest;
import com.escale.client.dto.response.ClientContactResponse;
import com.escale.client.entity.Client;
import com.escale.client.entity.ClientContact;
import com.escale.client.entity.ClientContact.ContactDetails;
import com.escale.client.mapper.ClientMapper;
import com.escale.client.repository.ClientContactRepository;
import com.escale.client.repository.ClientRepository;
import com.escale.common.exception.ResourceNotFoundException;
import com.escale.common.exception.ValidationException;
import com.escale.common.util.TextNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contacts d'un client. Au plus un contact principal par client (garanti aussi par un index unique) ;
 * désigner un nouveau contact principal retire ce statut au précédent.
 */
@Service
@Transactional(readOnly = true)
public class ClientContactService {

    private static final Logger log = LoggerFactory.getLogger(ClientContactService.class);

    private final ClientRepository clientRepository;
    private final ClientContactRepository contactRepository;

    public ClientContactService(ClientRepository clientRepository, ClientContactRepository contactRepository) {
        this.clientRepository = clientRepository;
        this.contactRepository = contactRepository;
    }

    public List<ClientContactResponse> list(UUID clientId) {
        assertClientExists(clientId);
        return contactRepository.findByClientIdOrderByPrimaryDescLastNameAscFirstNameAsc(clientId).stream()
                .map(contact -> ClientMapper.toResponse(contact, clientId))
                .toList();
    }

    @Transactional
    public ClientContactResponse add(UUID clientId, ClientContactRequest request) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> ResourceNotFoundException.of("Client", clientId));
        ClientContact contact = contactRepository.save(ClientContact.create(client, normalize(request)));
        if (request.primary()) {
            makePrimary(clientId, contact);
        }
        contactRepository.flush();
        log.info("Contact {} ajouté au client {}", contact.getId(), client.getCode());
        return ClientMapper.toResponse(contact, clientId);
    }

    @Transactional
    public ClientContactResponse update(UUID clientId, UUID contactId, ClientContactRequest request) {
        ClientContact contact = findContact(clientId, contactId);
        contact.update(normalize(request));
        if (request.primary()) {
            makePrimary(clientId, contact);
        } else {
            contact.unmarkPrimary();
        }
        contactRepository.flush();
        return ClientMapper.toResponse(contact, clientId);
    }

    /** Un contact n'est pas une donnée historisée : sa suppression est définitive. */
    @Transactional
    public void delete(UUID clientId, UUID contactId) {
        contactRepository.delete(findContact(clientId, contactId));
        log.info("Contact {} du client {} supprimé", contactId, clientId);
    }

    /**
     * L'ancien contact principal est d'abord enregistré comme secondaire : l'index unique partiel
     * est vérifié à chaque instruction, l'ordre des mises à jour compte.
     */
    private void makePrimary(UUID clientId, ClientContact contact) {
        contactRepository.findByClientIdAndPrimaryTrue(clientId)
                .filter(current -> !current.getId().equals(contact.getId()))
                .ifPresent(current -> {
                    current.unmarkPrimary();
                    contactRepository.flush();
                });
        contact.markPrimary();
    }

    private ContactDetails normalize(ClientContactRequest request) {
        String email = TextNormalizer.lowerCaseOrNull(request.email());
        String phone = TextNormalizer.trimToNull(request.phone());
        if (email == null && phone == null) {
            throw ValidationException.ofField("email", "Un email ou un téléphone est obligatoire pour joindre le contact.");
        }
        return new ContactDetails(
                TextNormalizer.collapseWhitespace(request.firstName()),
                TextNormalizer.collapseWhitespace(request.lastName()),
                TextNormalizer.collapseWhitespace(request.jobTitle()),
                email,
                phone);
    }

    private ClientContact findContact(UUID clientId, UUID contactId) {
        assertClientExists(clientId);
        return contactRepository.findByIdAndClientId(contactId, clientId)
                .orElseThrow(() -> ResourceNotFoundException.of("Contact", contactId));
    }

    private void assertClientExists(UUID clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw ResourceNotFoundException.of("Client", clientId);
        }
    }
}
