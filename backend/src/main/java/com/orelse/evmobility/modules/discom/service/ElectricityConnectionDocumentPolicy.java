package com.orelse.evmobility.modules.discom.service;

import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.discom.entity.ElectricityConnection;
import com.orelse.evmobility.modules.discom.repository.ElectricityConnectionRepository;
import com.orelse.evmobility.modules.documents.service.ContentValidator;
import com.orelse.evmobility.modules.documents.service.DocumentOwnerPolicy;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Electricity documents (bills, sanction letters, meter test reports) attached to an electricity connection.
 * Read: same scope as the connection (organization, assigned site, or DISCOM officer region) plus DOCUMENT_VIEW.
 * Upload: ELEC_CONNECTION_MANAGE within the owning organization. Verify: DOCUMENT_VERIFY within the owning organization.
 */
@Component
@RequiredArgsConstructor
public class ElectricityConnectionDocumentPolicy implements DocumentOwnerPolicy {

    public static final String OWNER_TYPE = "ELECTRICITY_CONNECTION";
    private static final Set<String> ANY = Set.of(ContentValidator.PDF, ContentValidator.PNG, ContentValidator.JPEG);

    private final ElectricityConnectionRepository connectionRepository;
    private final DiscomScope scope;

    @Override
    public Set<String> ownerTypes() {
        return Set.of(OWNER_TYPE);
    }

    @Override
    public Map<String, Set<String>> documentTypes(String ownerType) {
        return Map.of("ELECTRICITY_BILL", ANY, "DISCOM_SANCTION_LETTER", ANY, "METER_TEST_REPORT", ANY,
                "LOAD_ENHANCEMENT_APPROVAL", ANY, "OTHER", ANY);
    }

    @Override
    public Owner resolveReadable(String ownerType, UUID ownerId) {
        ElectricityConnection c = connectionRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Electricity connection", "id", ownerId));
        UserPrincipal p = scope.principal();
        if (!p.isSuperAdmin() && !p.hasAuthority("DOCUMENT_VIEW")) {
            throw new ResourceNotFoundException("Electricity connection", "id", ownerId);
        }
        scope.require(c.getOrganizationId(), c.getSiteId(), c.getRegionId(), "Electricity connection", ownerId);
        return new Owner(OWNER_TYPE, c.getId(), c.getOrganizationId(), c.getConsumerNumber());
    }

    @Override
    public void assertCanUpload(Owner owner, String documentTypeCode) {
        if (!scope.principal().hasAuthority("ELEC_CONNECTION_MANAGE") && !scope.principal().isSuperAdmin()) {
            throw new AccessDeniedException("You are not allowed to upload electricity documents.");
        }
        scope.requireTenantWrite(owner.organizationId(), siteOf(owner));
    }

    @Override
    public void assertCanVerify(Owner owner) {
        if (!scope.principal().hasAuthority("DOCUMENT_VERIFY") && !scope.principal().isSuperAdmin()) {
            throw new AccessDeniedException("You are not allowed to verify documents.");
        }
        scope.requireTenantWrite(owner.organizationId(), siteOf(owner));
    }

    private UUID siteOf(Owner owner) {
        return connectionRepository.findById(owner.ownerId()).map(ElectricityConnection::getSiteId).orElse(null);
    }
}
