package com.orelse.evmobility.modules.documents.service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Resource-ownership rules for one or more document owner types. Each business module that owns documents provides
 * an implementation; {@link DocumentService} consults it on every operation.
 */
public interface DocumentOwnerPolicy {

    /** Resolved owner. organizationId is the tenant the document belongs to. */
    record Owner(String ownerType, UUID ownerId, UUID organizationId, String label) { }

    Set<String> ownerTypes();

    /** Document types allowed for the owner type, each with its accepted content types. */
    Map<String, Set<String>> documentTypes(String ownerType);

    /** Returns the owner if the current user may see it; otherwise throws 404 (existence is not revealed). */
    Owner resolveReadable(String ownerType, UUID ownerId);

    /** Throws 403 unless the current user may upload or replace this document type on this owner now. */
    void assertCanUpload(Owner owner, String documentTypeCode);

    /** Throws 403 unless the current user may verify or reject documents of this owner. */
    void assertCanVerify(Owner owner);
}
