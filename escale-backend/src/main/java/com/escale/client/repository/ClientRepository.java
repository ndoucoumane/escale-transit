package com.escale.client.repository;

import java.util.Optional;
import java.util.UUID;

import com.escale.client.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface ClientRepository extends JpaRepository<Client, UUID>, JpaSpecificationExecutor<Client> {

    Optional<Client> findByCode(String code);

    boolean existsByNinea(String ninea);

    boolean existsByNineaAndIdNot(String ninea, UUID id);

    boolean existsByNif(String nif);

    boolean existsByNifAndIdNot(String nif, UUID id);

    @Query(value = "select nextval('client_code_seq')", nativeQuery = true)
    long nextCodeNumber();
}
