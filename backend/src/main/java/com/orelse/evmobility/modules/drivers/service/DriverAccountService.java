package com.orelse.evmobility.modules.drivers.service;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.entity.Role;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.repository.RoleRepository;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.auth.service.InvitationService;
import com.orelse.evmobility.modules.charging.service.VehicleCompatibility;
import com.orelse.evmobility.modules.chargers.entity.enums.ConnectorType;
import com.orelse.evmobility.modules.drivers.entity.DriverFavourite;
import com.orelse.evmobility.modules.drivers.entity.DriverProfile;
import com.orelse.evmobility.modules.drivers.repository.DriverFavouriteRepository;
import com.orelse.evmobility.modules.drivers.repository.DriverProfileRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.entity.enums.VehicleStatus;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/** B2C driver account: self-registration, profile, own vehicles and favourite stations. Ownership is always the caller. */
@Service
@RequiredArgsConstructor
public class DriverAccountService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DriverProfileRepository profileRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverFavouriteRepository favouriteRepository;
    private final SiteRepository siteRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Value("${app.drivers.self-registration-enabled:false}")
    private boolean selfRegistrationEnabled;

    public record RegisterRequest(String email, String password, String fullName, String phoneNumber) { }
    public record Profile(UUID userId, String email, String fullName, String phoneNumber, UUID defaultVehicleId, boolean emailVerified) { }
    public record ProfileUpdate(String fullName, String phoneNumber, UUID defaultVehicleId) { }
    public record VehicleRequest(String licensePlate, String make, String model, BigDecimal batteryCapacityKwh,
                                 List<String> connectorTypes, String vin) { }
    public record VehicleView(UUID id, String licensePlate, String make, String model, BigDecimal batteryCapacityKwh,
                              List<String> connectorTypes, String status, boolean isDefault) { }
    public record FavouriteView(UUID siteId, String name, String city, Instant addedAt) { }

    @Transactional
    public Profile register(RegisterRequest r) {
        if (!selfRegistrationEnabled) {
            throw new ConflictException("Driver sign-up is not open yet.");
        }
        if (r == null || r.email() == null || r.email().isBlank() || r.fullName() == null || r.fullName().isBlank()) {
            throw new BadRequestException("Email and full name are required.");
        }
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || email.length() > 254) throw new BadRequestException("Enter a valid email address.");
        InvitationService.checkPassword(r.password(), email);
        if (userRepository.existsByEmail(email)) {
            // Same response shape for existing emails would hide enumeration, but the account form needs a clear
            // answer; the endpoint is rate-limited per IP to limit probing.
            throw new ConflictException("An account with this email already exists. Sign in instead.");
        }
        Role driver = roleRepository.findByName("DRIVER").orElseThrow(() -> new IllegalStateException("DRIVER role missing"));
        User user = User.builder().email(email).fullName(r.fullName().trim())
                .phoneNumber(r.phoneNumber() != null && !r.phoneNumber().isBlank() ? r.phoneNumber().trim() : null)
                .passwordHash(passwordEncoder.encode(r.password())).role(driver).roles(new LinkedHashSet<>(List.of(driver)))
                .status("ACTIVE").enabled(true).userType("DRIVER").build();
        user = userRepository.save(user);
        profileRepository.save(DriverProfile.builder().userId(user.getId()).build());
        auditLogService.logEvent(user.getId(), email, "DRIVER", null, "DRIVER_REGISTERED", "USER", user.getId().toString(),
                "SUCCESS", "Driver self-registration (email not verified: no email provider configured)", null);
        return toProfile(user, null);
    }

    @Transactional
    public Profile profile(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        DriverProfile p = profileRepository.findByUserId(userId)
                .orElseGet(() -> profileRepository.save(DriverProfile.builder().userId(userId).build()));
        return toProfile(user, p.getDefaultVehicleId());
    }

    @Transactional
    public Profile updateProfile(UUID userId, ProfileUpdate u) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (u.fullName() != null) {
            if (u.fullName().isBlank() || u.fullName().length() > 150) throw new BadRequestException("Enter your name.");
            user.setFullName(u.fullName().trim());
        }
        if (u.phoneNumber() != null) user.setPhoneNumber(u.phoneNumber().isBlank() ? null : u.phoneNumber().trim());
        userRepository.save(user);
        DriverProfile p = profileRepository.findByUserId(userId)
                .orElseGet(() -> DriverProfile.builder().userId(userId).build());
        if (u.defaultVehicleId() != null) {
            ownVehicle(userId, u.defaultVehicleId());
            p.setDefaultVehicleId(u.defaultVehicleId());
        }
        profileRepository.save(p);
        auditLogService.logCurrentActor("DRIVER_PROFILE_UPDATED", "USER", userId.toString(), "SUCCESS", "Driver updated own profile");
        return toProfile(user, p.getDefaultVehicleId());
    }

    @Transactional(readOnly = true)
    public List<VehicleView> vehicles(UUID userId) {
        UUID def = profileRepository.findByUserId(userId).map(DriverProfile::getDefaultVehicleId).orElse(null);
        return vehicleRepository.findByOwnerUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(v -> v.getStatus() != VehicleStatus.DECOMMISSIONED)
                .map(v -> toView(v, def)).toList();
    }

    @Transactional
    public VehicleView addVehicle(UUID userId, VehicleRequest r) {
        validate(r);
        String plate = normalizePlate(r.licensePlate());
        if (vehicleRepository.findByLicensePlate(plate).isPresent()) {
            throw new ConflictException("A vehicle with this registration number is already registered.");
        }
        Vehicle v = vehicleRepository.save(Vehicle.builder().licensePlate(plate).make(r.make().trim()).model(r.model().trim())
                .batteryCapacityKwh(r.batteryCapacityKwh()).supportedConnectors(connectors(r.connectorTypes()))
                .vin(r.vin() != null && !r.vin().isBlank() ? r.vin().trim().toUpperCase(Locale.ROOT) : null)
                .status(VehicleStatus.ACTIVE).ownerUserId(userId).build());
        DriverProfile p = profileRepository.findByUserId(userId).orElseGet(() -> DriverProfile.builder().userId(userId).build());
        if (p.getDefaultVehicleId() == null) {
            p.setDefaultVehicleId(v.getId());
            profileRepository.save(p);
        }
        auditLogService.logCurrentActor("DRIVER_VEHICLE_ADDED", "VEHICLE", v.getId().toString(), "SUCCESS", "Driver added vehicle " + plate);
        return toView(v, p.getDefaultVehicleId());
    }

    @Transactional
    public VehicleView updateVehicle(UUID userId, UUID vehicleId, VehicleRequest r) {
        Vehicle v = ownVehicle(userId, vehicleId);
        validate(r);
        String plate = normalizePlate(r.licensePlate());
        vehicleRepository.findByLicensePlate(plate).filter(o -> !o.getId().equals(v.getId())).ifPresent(o -> {
            throw new ConflictException("A vehicle with this registration number is already registered.");
        });
        v.setLicensePlate(plate);
        v.setMake(r.make().trim());
        v.setModel(r.model().trim());
        v.setBatteryCapacityKwh(r.batteryCapacityKwh());
        v.setSupportedConnectors(connectors(r.connectorTypes()));
        vehicleRepository.save(v);
        auditLogService.logCurrentActor("DRIVER_VEHICLE_UPDATED", "VEHICLE", v.getId().toString(), "SUCCESS", "Driver updated vehicle " + plate);
        return toView(v, profileRepository.findByUserId(userId).map(DriverProfile::getDefaultVehicleId).orElse(null));
    }

    /** Retires the vehicle (kept for session history; never hard-deleted). */
    @Transactional
    public void removeVehicle(UUID userId, UUID vehicleId) {
        Vehicle v = ownVehicle(userId, vehicleId);
        v.setStatus(VehicleStatus.DECOMMISSIONED);
        vehicleRepository.save(v);
        profileRepository.findByUserId(userId).filter(p -> vehicleId.equals(p.getDefaultVehicleId())).ifPresent(p -> {
            p.setDefaultVehicleId(null);
            profileRepository.save(p);
        });
        auditLogService.logCurrentActor("DRIVER_VEHICLE_REMOVED", "VEHICLE", v.getId().toString(), "SUCCESS", "Driver removed vehicle " + v.getLicensePlate());
    }

    @Transactional(readOnly = true)
    public Vehicle ownVehicle(UUID userId, UUID vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .filter(v -> userId.equals(v.getOwnerUserId()) && v.getStatus() != VehicleStatus.DECOMMISSIONED)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle", "id", vehicleId));
    }

    @Transactional(readOnly = true)
    public List<FavouriteView> favourites(UUID userId) {
        return favouriteRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(f -> siteRepository.findById(f.getSiteId())
                        .filter(s -> Boolean.TRUE.equals(s.getIsPublic()) && s.getStatus() == SiteStatus.ACTIVE)
                        .map(s -> new FavouriteView(s.getId(), s.getName(), s.getCity(), f.getCreatedAt())).orElse(null))
                .filter(Objects::nonNull).toList();
    }

    @Transactional
    public void addFavourite(UUID userId, UUID siteId) {
        Site site = siteRepository.findById(siteId)
                .filter(s -> Boolean.TRUE.equals(s.getIsPublic()) && s.getStatus() == SiteStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Station", "id", siteId));
        if (favouriteRepository.findByUserIdAndSiteId(userId, site.getId()).isEmpty()) {
            favouriteRepository.save(DriverFavourite.builder().userId(userId).siteId(site.getId()).createdAt(Instant.now()).build());
        }
    }

    @Transactional
    public void removeFavourite(UUID userId, UUID siteId) {
        favouriteRepository.findByUserIdAndSiteId(userId, siteId).ifPresent(favouriteRepository::delete);
    }

    private static void validate(VehicleRequest r) {
        if (r == null || r.licensePlate() == null || r.licensePlate().isBlank() || r.make() == null || r.make().isBlank()
                || r.model() == null || r.model().isBlank()) {
            throw new BadRequestException("Registration number, make and model are required.");
        }
        if (r.batteryCapacityKwh() == null || r.batteryCapacityKwh().signum() <= 0 || r.batteryCapacityKwh().compareTo(new BigDecimal("500")) > 0) {
            throw new BadRequestException("Battery capacity must be between 0 and 500 kWh.");
        }
        if (r.connectorTypes() == null || r.connectorTypes().isEmpty()) {
            throw new BadRequestException("Select at least one connector type your vehicle supports.");
        }
        String plate = normalizePlate(r.licensePlate());
        if (!plate.matches("^[A-Z0-9]{4,15}$")) throw new BadRequestException("Enter a valid registration number.");
    }

    private static String connectors(List<String> types) {
        Set<String> valid = Arrays.stream(ConnectorType.values()).map(Enum::name).collect(Collectors.toSet());
        List<String> out = new ArrayList<>();
        for (String t : types) {
            String n = t == null ? "" : t.trim().toUpperCase(Locale.ROOT);
            if (!valid.contains(n)) throw new BadRequestException("Unknown connector type: " + t);
            if (!out.contains(n)) out.add(n);
        }
        return String.join(",", out);
    }

    static String normalizePlate(String p) {
        return p == null ? "" : p.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    private static VehicleView toView(Vehicle v, UUID defaultId) {
        return new VehicleView(v.getId(), v.getLicensePlate(), v.getMake(), v.getModel(), v.getBatteryCapacityKwh(),
                new ArrayList<>(VehicleCompatibility.connectors(v)).stream().sorted().toList(), v.getStatus().name(), v.getId().equals(defaultId));
    }

    private static Profile toProfile(User u, UUID defaultVehicleId) {
        return new Profile(u.getId(), u.getEmail(), u.getFullName(), u.getPhoneNumber(), defaultVehicleId, false);
    }
}
