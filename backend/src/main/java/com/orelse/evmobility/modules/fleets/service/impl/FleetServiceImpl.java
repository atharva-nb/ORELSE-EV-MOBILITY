package com.orelse.evmobility.modules.fleets.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.entity.UserFleetAccess;
import com.orelse.evmobility.modules.auth.repository.OrganizationRepository;
import com.orelse.evmobility.modules.auth.repository.UserFleetAccessRepository;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.fleets.dto.request.AddFleetDriverRequest;
import com.orelse.evmobility.modules.fleets.dto.request.AssignFleetVehicleRequest;
import com.orelse.evmobility.modules.fleets.dto.request.CreateFleetRequest;
import com.orelse.evmobility.modules.fleets.dto.request.UpdateFleetRequest;
import com.orelse.evmobility.modules.fleets.dto.response.FleetDriverResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetUtilizationResponse;
import com.orelse.evmobility.modules.fleets.dto.response.FleetVehicleResponse;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetDriver;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import com.orelse.evmobility.modules.fleets.mapper.FleetMapper;
import com.orelse.evmobility.modules.fleets.repository.FleetDriverRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository;
import com.orelse.evmobility.modules.fleets.service.FleetService;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FleetServiceImpl implements FleetService {

    private final FleetRepository fleetRepository;
    private final FleetDriverRepository fleetDriverRepository;
    private final FleetVehicleRepository fleetVehicleRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final UserFleetAccessRepository userFleetAccessRepository;
    private final VehicleRepository vehicleRepository;
    private final ChargingSessionRepository sessionRepository;
    private final FleetMapper fleetMapper;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public FleetResponse createFleet(CreateFleetRequest request) {
        log.info("Creating fleet account with code: {}", request.getFleetCode());
        if (fleetRepository.existsByFleetCode(request.getFleetCode())) {
            throw new ConflictException("Fleet code already exists: " + request.getFleetCode());
        }

        UserPrincipal actor = accessControlService.getCurrentPrincipal();
        UUID targetOrgId = accessControlService.resolveOrganizationScope(request.getOrganizationId());
        Organization organization = targetOrgId != null
                ? organizationRepository.findById(targetOrgId)
                        .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", targetOrgId))
                : organizationRepository.findAllByOrderByNameAsc().stream().findFirst().orElse(null);

        User manager = userRepository.findById(request.getManagerUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getManagerUserId()));

        Fleet fleet = Fleet.builder()
                .fleetCode(request.getFleetCode().toUpperCase().trim())
                .companyName(request.getCompanyName().trim())
                .taxRegistrationNo(request.getTaxRegistrationNo() != null ? request.getTaxRegistrationNo().trim() : null)
                .billingModel(request.getBillingModel())
                .creditLimit(request.getCreditLimit() != null ? request.getCreditLimit() : BigDecimal.ZERO)
                .currentBalance(BigDecimal.ZERO)
                .managerUser(manager)
                .organization(organization)
                .status(FleetStatus.ACTIVE)
                .build();

        Fleet saved = fleetRepository.save(fleet);

        if (!userFleetAccessRepository.existsByUserIdAndFleetId(manager.getId(), saved.getId())) {
            userFleetAccessRepository.save(UserFleetAccess.builder()
                    .user(manager)
                    .fleet(saved)
                    .assignedBy(actor.getId())
                    .build());
        }

        auditLogService.logCurrentActor(
                "FLEET_CREATED",
                "FLEET",
                saved.getId().toString(),
                "SUCCESS",
                "Created fleet " + saved.getFleetCode() + " (" + saved.getCompanyName() + ")"
        );
        return fleetMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FleetResponse getFleetById(UUID id) {
        Fleet fleet = fleetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", id));
        accessControlService.assertFleetAccess(fleet);
        return fleetMapper.toResponse(fleet);
    }

    @Override
    @Transactional(readOnly = true)
    public FleetResponse getFleetByCode(String fleetCode) {
        Fleet fleet = fleetRepository.findByFleetCode(fleetCode)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "fleetCode", fleetCode));
        accessControlService.assertFleetAccess(fleet);
        return fleetMapper.toResponse(fleet);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FleetResponse> searchFleets(FleetStatus status, String query, Pageable pageable) {
        UserPrincipal principal = accessControlService.getCurrentPrincipal();
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        boolean useFleetFilter = accessControlService.isFleetScoped(principal);
        Set<UUID> allowedFleetIds = principal.getAssignedFleetIds();

        if (useFleetFilter && allowedFleetIds.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }

        String cleanQuery = (query != null && !query.trim().isEmpty())
                ? "%" + query.trim().toLowerCase() + "%"
                : null;
        Page<Fleet> page = fleetRepository.searchScopedFleets(
                orgId,
                useFleetFilter,
                useFleetFilter ? allowedFleetIds : List.of(UUID.randomUUID()),
                status,
                cleanQuery,
                pageable
        );
        return PageResponse.from(page.map(fleetMapper::toResponse));
    }

    @Override
    @Transactional
    public FleetResponse updateFleet(UUID id, UpdateFleetRequest request) {
        Fleet fleet = fleetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", id));
        accessControlService.assertFleetAccess(fleet);

        if (request.getCompanyName() != null) fleet.setCompanyName(request.getCompanyName().trim());
        if (request.getTaxRegistrationNo() != null) fleet.setTaxRegistrationNo(request.getTaxRegistrationNo().trim());
        if (request.getBillingModel() != null) fleet.setBillingModel(request.getBillingModel());
        if (request.getCreditLimit() != null) fleet.setCreditLimit(request.getCreditLimit());
        if (request.getStatus() != null) fleet.setStatus(request.getStatus());

        if (request.getManagerUserId() != null) {
            User manager = userRepository.findById(request.getManagerUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getManagerUserId()));
            fleet.setManagerUser(manager);
        }

        Fleet updated = fleetRepository.save(fleet);
        auditLogService.logCurrentActor(
                "FLEET_UPDATED",
                "FLEET",
                updated.getId().toString(),
                "SUCCESS",
                "Updated fleet " + updated.getFleetCode()
        );
        return fleetMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public FleetDriverResponse addDriverToFleet(UUID fleetId, AddFleetDriverRequest request) {
        log.info("Adding driver {} to fleet {}", request.getUserId(), fleetId);
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);

        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        if (fleetDriverRepository.existsByFleetIdAndUserId(fleetId, user.getId())) {
            throw new ConflictException("Driver is already registered under this fleet.");
        }

        FleetDriver driver = FleetDriver.builder()
                .fleet(fleet)
                .user(user)
                .driverLicenseNumber(request.getDriverLicenseNumber())
                .rfidTag(request.getRfidTag())
                .dailyChargingKwhQuota(request.getDailyChargingKwhQuota())
                .status("ACTIVE")
                .build();

        FleetDriver saved = fleetDriverRepository.save(driver);
        auditLogService.logCurrentActor(
                "FLEET_DRIVER_ADDED",
                "FLEET",
                fleet.getId().toString(),
                "SUCCESS",
                "Added driver " + user.getEmail() + " to fleet " + fleet.getFleetCode()
        );
        return fleetMapper.toDriverResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FleetDriverResponse> getFleetDrivers(UUID fleetId) {
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);
        return fleetDriverRepository.findByFleetId(fleetId).stream()
                .map(fleetMapper::toDriverResponse)
                .toList();
    }

    @Override
    @Transactional
    public void updateFleetBalance(UUID fleetId, BigDecimal delta) {
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        fleet.setCurrentBalance(fleet.getCurrentBalance().add(delta));
        fleetRepository.save(fleet);
    }

    @Override
    @Transactional
    public FleetVehicleResponse assignVehicleToFleet(UUID fleetId, AssignFleetVehicleRequest request) {
        log.info("Assigning vehicle {} to fleet {}", request.getVehicleId(), fleetId);
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);

        Vehicle vehicle = vehicleRepository.findById(request.getVehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle", "id", request.getVehicleId()));

        Optional<FleetVehicle> activeAssignment = fleetVehicleRepository.findByVehicleIdAndIsActiveTrue(vehicle.getId());
        if (activeAssignment.isPresent()) {
            if (activeAssignment.get().getFleet().getId().equals(fleetId)) {
                throw new ConflictException("Vehicle is already assigned to this fleet.");
            } else {
                throw new ConflictException("Vehicle is currently actively assigned to fleet: " +
                        activeAssignment.get().getFleet().getFleetCode());
            }
        }

        FleetVehicle fleetVehicle = FleetVehicle.builder()
                .fleet(fleet)
                .vehicle(vehicle)
                .assignedAt(Instant.now())
                .isActive(true)
                .dailyChargingKwhQuota(request.getDailyChargingKwhQuota() != null ? request.getDailyChargingKwhQuota() : new BigDecimal("120.00"))
                .notes(request.getNotes())
                .build();

        FleetVehicle saved = fleetVehicleRepository.save(fleetVehicle);
        auditLogService.logCurrentActor(
                "FLEET_VEHICLE_ASSIGNED",
                "FLEET",
                fleet.getId().toString(),
                "SUCCESS",
                "Assigned vehicle " + vehicle.getLicensePlate() + " to fleet " + fleet.getFleetCode()
        );
        return mapToFleetVehicleResponse(saved);
    }

    @Override
    @Transactional
    public void unassignVehicleFromFleet(UUID fleetId, UUID vehicleId) {
        log.info("Unassigning vehicle {} from fleet {}", vehicleId, fleetId);
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);

        Optional<FleetVehicle> link = fleetVehicleRepository.findByVehicleIdAndIsActiveTrue(vehicleId);
        if (link.isEmpty() || !link.get().getFleet().getId().equals(fleetId)) {
            throw new BadRequestException("Vehicle is not actively assigned to this fleet.");
        }

        FleetVehicle fv = link.get();
        fv.setIsActive(false);
        fv.setUnassignedAt(Instant.now());
        fleetVehicleRepository.save(fv);
        auditLogService.logCurrentActor(
                "FLEET_VEHICLE_UNASSIGNED",
                "FLEET",
                fleet.getId().toString(),
                "SUCCESS",
                "Unassigned vehicle " + vehicleId + " from fleet " + fleet.getFleetCode()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<FleetVehicleResponse> getFleetAssignedVehicles(UUID fleetId) {
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);
        return fleetVehicleRepository.findByFleetIdAndIsActiveTrue(fleetId).stream()
                .map(this::mapToFleetVehicleResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public FleetUtilizationResponse getFleetUtilization(UUID fleetId) {
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);

        List<FleetVehicle> assignedVehicles = fleetVehicleRepository.findByFleetIdAndIsActiveTrue(fleetId);
        long activeCount = assignedVehicles.size();

        long activeSessions = sessionRepository.countActiveSessionsByFleetId(fleetId);
        BigDecimal totalEnergy = sessionRepository.calculateTotalEnergyByFleetId(fleetId);

        BigDecimal totalDailyQuota = assignedVehicles.stream()
                .map(FleetVehicle::getDailyChargingKwhQuota)
                .filter(q -> q != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        double creditUtilization = 0.0;
        if (fleet.getCreditLimit() != null && fleet.getCreditLimit().compareTo(BigDecimal.ZERO) > 0) {
            creditUtilization = fleet.getCurrentBalance()
                    .divide(fleet.getCreditLimit(), 4, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"))
                    .doubleValue();
        }

        return FleetUtilizationResponse.builder()
                .fleetId(fleet.getId())
                .fleetCode(fleet.getFleetCode())
                .companyName(fleet.getCompanyName())
                .status(fleet.getStatus())
                .billingModel(fleet.getBillingModel())
                .creditLimit(fleet.getCreditLimit())
                .currentBalance(fleet.getCurrentBalance())
                .creditUtilizationPercentage(Math.round(creditUtilization * 100.0) / 100.0)
                .totalAssignedVehicles(activeCount)
                .activeAssignedVehicles(activeCount)
                .activeChargingSessions(activeSessions)
                .totalEnergyConsumedKwh(totalEnergy)
                .totalDailyQuotaAllocatedKwh(totalDailyQuota)
                .build();
    }

    private FleetVehicleResponse mapToFleetVehicleResponse(FleetVehicle fv) {
        Vehicle v = fv.getVehicle();
        return FleetVehicleResponse.builder()
                .id(fv.getId())
                .fleetId(fv.getFleet().getId())
                .fleetCode(fv.getFleet().getFleetCode())
                .vehicleId(v.getId())
                .licensePlate(v.getLicensePlate())
                .vin(v.getVin())
                .make(v.getMake())
                .model(v.getModel())
                .batteryCapacityKwh(v.getBatteryCapacityKwh())
                .supportedConnectors(v.getSupportedConnectors())
                .dailyChargingKwhQuota(fv.getDailyChargingKwhQuota())
                .isActive(fv.getIsActive())
                .assignedAt(fv.getAssignedAt())
                .unassignedAt(fv.getUnassignedAt())
                .notes(fv.getNotes())
                .build();
    }
}
