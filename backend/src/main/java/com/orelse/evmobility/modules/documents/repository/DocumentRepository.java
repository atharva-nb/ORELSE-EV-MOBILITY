package com.orelse.evmobility.modules.documents.repository;

import com.orelse.evmobility.modules.documents.entity.Document;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {
    List<Document> findByOwnerTypeAndOwnerIdOrderByCreatedAtDesc(String ownerType, UUID ownerId);

    List<Document> findByOwnerTypeAndOwnerIdAndStatusIn(String ownerType, UUID ownerId, Collection<String> statuses);

    Optional<Document> findByReplacesDocumentId(UUID replacesDocumentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Document d where d.id = :id")
    Optional<Document> lockById(@Param("id") UUID id);
}
