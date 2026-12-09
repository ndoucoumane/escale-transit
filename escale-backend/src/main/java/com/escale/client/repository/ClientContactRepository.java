package com.escale.client.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.escale.client.entity.ClientContact;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientContactRepository extends JpaRepository<ClientContact, UUID> {

    /** Contacts d'un client : volume borné (quelques interlocuteurs), renvoyés sans pagination. */
    List<ClientContact> findByClientIdOrderByPrimaryDescLastNameAscFirstNameAsc(UUID clientId);

    Optional<ClientContact> findByIdAndClientId(UUID id, UUID clientId);

    Optional<ClientContact> findByClientIdAndPrimaryTrue(UUID clientId);
}
