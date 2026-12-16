package com.escale.transit.repository;

import java.util.List;
import java.util.UUID;

import com.escale.transit.entity.DocumentAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentAttachmentRepository extends JpaRepository<DocumentAttachment, UUID> {

    List<DocumentAttachment> findByDeclarationIdOrderByCreatedAtAsc(UUID declarationId);

    List<DocumentAttachment> findByBillOfLadingIdOrderByCreatedAtAsc(UUID billOfLadingId);

    List<DocumentAttachment> findByAirWaybillIdOrderByCreatedAtAsc(UUID airWaybillId);

    List<DocumentAttachment> findByFeeIdOrderByCreatedAtAsc(UUID feeId);

    long countByDeclarationId(UUID declarationId);

    long countByBillOfLadingId(UUID billOfLadingId);

    long countByAirWaybillId(UUID airWaybillId);

    long countByFeeId(UUID feeId);
}
