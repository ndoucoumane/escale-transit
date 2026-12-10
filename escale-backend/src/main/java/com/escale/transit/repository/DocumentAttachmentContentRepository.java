package com.escale.transit.repository;

import java.util.UUID;

import com.escale.transit.entity.DocumentAttachmentContent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentAttachmentContentRepository extends JpaRepository<DocumentAttachmentContent, UUID> {
}
