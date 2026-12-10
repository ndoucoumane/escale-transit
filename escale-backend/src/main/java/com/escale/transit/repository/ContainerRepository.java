package com.escale.transit.repository;

import java.util.Optional;
import java.util.UUID;

import com.escale.transit.entity.Container;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContainerRepository extends JpaRepository<Container, UUID> {

    /**
     * Verrouille le conteneur pendant son rattachement : deux rattachements simultanés du même
     * conteneur à deux dossiers différents sont sérialisés, le second voit le premier.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Container c where c.containerNumber = :number")
    Optional<Container> lockByContainerNumber(@Param("number") String containerNumber);

    Page<Container> findByContainerNumberContaining(String fragment, Pageable pageable);
}
