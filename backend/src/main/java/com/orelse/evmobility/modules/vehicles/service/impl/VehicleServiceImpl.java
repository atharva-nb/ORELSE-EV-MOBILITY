package com.orelse.evmobility.modules.vehicles.service.impl;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.entity.FleetVehicle;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.fleets.repository.FleetVehicleRepository;
import com.orelse.evmobility.modules.vehicles.dto.request.CreateVehicleRequest;
import com.orelse.evmobility.modules.vehicles.dto.request.UpdateVehicleRequest;
import com.orelse.evmobility.modules.vehicles.dto.response.VehicleResponse;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import com.orelse.evmobility.modules.vehicles.mapper.VehicleMapper;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import com.orelse.evmobility.modules.vehicles.service.VehicleService;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class VehicleServiceImpl implements VehicleService {

    private final VehicleRepository vehicleRepository;
    private final FleetRepository fleetRepository;
    private final FleetVehicleRepository fleetVehicleRepository;
    private final VehicleMapper vehicleMapper;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public VehicleResponse createVehicle(CreateVehicleRequest request) {
        log.info("Registering vehicle with plate: {}", request.getLicensePlate());
        UserPrincipal principal = accessControlService.getCurrentPrincipal();

        Fleet targetFleet = null;
        if (request.getFleetId() != null) {
            targetFleet = fleetRepository.findById(request.getFleetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", request.getFleetId()));
            accessControlService.assertFleetAccess(targetFleet);
        } else if (accessControlService.isFleetScoped(principal)) {
            throw new AccessDeniedException("Fleet Managers must assign newly created vehicles to an authorized fleet.");
        }

        if (vehicleRepository.existsByLicensePlate(request.getLicensePlate())) {
            throw new ConflictException("Vehicle with license plate already exists: " + request.getLicensePlate());
        }
        if (vehicleRepository.existsByVin(request.getVin())) {
            throw new ConflictException("Vehicle with VIN already exists: " + request.getVin());
        }

        Vehicle vehicle = Vehicle.builder()
                .licensePlate(request.getLicensePlate().toUpperCase().replaceAll("\\s+", ""))
                .vin(request.getVin().toUpperCase().trim())
                .make(request.getMake().trim())
                .model(request.getModel().trim())
                .batteryCapacityKwh(request.getBatteryCapacityKwh())
                .supportedConnectors(request.getSupportedConnectors().trim())
                .rfidTag(request.getRfidTag())
                .status(VehicleStatus.ACTIVE)
                .build();

        Vehicle saved = vehicleRepository.save(vehicle);

        if (targetFleet != null) {
            FleetVehicle fleetVehicle = FleetVehicle.builder()
                    .fleet(targetFleet)
                    .vehicle(saved)
                    .assignedAt(Instant.now())
                    .isActive(true)
                    .build();
            fleetVehicle = fleetVehicleRepository.save(fleetVehicle);
            saved.getFleetVehicles().add(fleetVehicle);
        }

        auditLogService.logCurrentActor(
                "VEHICLE_CREATED",
                "VEHICLE",
                saved.getId().toString(),
                "SUCCESS",
                "Registered vehicle " + saved.getLicensePlate()
        );
        return vehicleMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleResponse getVehicleById(UUID id) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle", "id", id));
        accessControlService.assertVehicleAccess(vehicle);
        return vehicleMapper.toResponse(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleResponse getVehicleByPlate(String licensePlate) {
        Vehicle vehicle = vehicleRepository.findByLicensePlate(licensePlate)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle", "licensePlate", licensePlate));
        accessControlService.assertVehicleAccess(vehicle);
        return vehicleMapper.toResponse(vehicle);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleResponse> getVehiclesByFleetId(UUID fleetId) {
        Fleet fleet = fleetRepository.findById(fleetId)
                .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
        accessControlService.assertFleetAccess(fleet);
        return fleetVehicleRepository.findByFleetIdAndIsActiveTrue(fleetId).stream()
                .map(FleetVehicle::getVehicle)
                .map(vehicleMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VehicleResponse> filterVehicles(UUID fleetId, VehicleStatus status, String query, Pageable pageable) {
        UUID orgId = accessControlService.resolveOrganizationScope(null);
        if (fleetId != null) {
            Fleet requestedFleet = fleetRepository.findById(fleetId)
                    .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", fleetId));
            accessControlService.assertFleetAccess(requestedFleet);
        }

        Set<UUID> allowedFleetFilter = accessControlService.resolveAllowedFleetFilter(fleetId);
        boolean useFleetFilter = allowedFleetFilter != null && fleetId == null;

        if (useFleetFilter && allowedFleetFilter.isEmpty()) {
            return PageResponse.from(Page.empty(pageable));
        }

        String cleanQuery = (query != null && !query.trim().isEmpty())
                ? "%" + query.trim().toLowerCase() + "%"
                : null;
        Page<Vehicle> page = vehicleRepository.filterScopedVehicles(
                orgId,
                useFleetFilter,
                useFleetFilter ? allowedFleetFilter : List.of(UUID.randomUUID()),
                fleetId,
                status,
                cleanQuery,
                pageable
        );
        return PageResponse.from(page.map(vehicleMapper::toResponse));
    }

    @Override
    @Transactional
    public VehicleResponse updateVehicle(UUID id, UpdateVehicleRequest request) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle", "id", id));
        accessControlService.assertVehicleAccess(vehicle);

        if (request.getFleetId() != null) {
            Fleet fleet = fleetRepository.findById(request.getFleetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", request.getFleetId()));
            accessControlService.assertFleetAccess(fleet);

            Optional<FleetVehicle> activeAssignment = fleetVehicleRepository.findByVehicleIdAndIsActiveTrue(vehicle.getId());
            if (activeAssignment.isPresent() && !activeAssignment.get().getFleet().getId().equals(fleet.getId())) {
                FleetVehicle old = activeAssignment.get();
                old.setIsActive(false);
                old.setUnassignedAt(Instant.now());
                fleetVehicleRepository.save(old);
            }

            if (activeAssignment.isEmpty() || !activeAssignment.get().getFleet().getId().equals(fleet.getId())) {
                FleetVehicle newAssignment = FleetVehicle.builder()
                        .fleet(fleet)
                        .vehicle(vehicle)
                        .assignedAt(Instant.now())
                        .isActive(true)
                        .build();
                fleetVehicleRepository.save(newAssignment);
            }
        }

        if (request.getMake() != null) vehicle.setMake(request.getMake().trim());
        if (request.getModel() != null) vehicle.setModel(request.getModel().trim());
        if (request.getBatteryCapacityKwh() != null) vehicle.setBatteryCapacityKwh(request.getBatteryCapacityKwh());
        if (request.getSupportedConnectors() != null) vehicle.setSupportedConnectors(request.getSupportedConnectors().trim());
        if (request.getRfidTag() != null) vehicle.setRfidTag(request.getRfidTag().trim());
        if (request.getStatus() != null) vehicle.setStatus(request.getStatus());

        Vehicle updated = vehicleRepository.save(vehicle);
        auditLogService.logCurrentActor(
                "VEHICLE_UPDATED",
                "VEHICLE",
                updated.getId().toString(),
                "SUCCESS",
                "Updated vehicle " + updated.getLicensePlate()
        );
        return vehicleMapper.toResponse(updated);
    }
}
