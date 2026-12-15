package com.orelse.evmobility.modules.charging.service;

import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.integration.cms.client.CmsClient;
import com.orelse.evmobility.integration.cms.dto.CmsCommandResult;
import com.orelse.evmobility.integration.common.service.LinkHealthService;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.chargers.entity.Charger;
import com.orelse.evmobility.modules.chargers.entity.Connector;
import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import com.orelse.evmobility.modules.chargers.repository.ConnectorRepository;
import com.orelse.evmobility.modules.drivers.service.DriverTokenService;
import com.orelse.evmobility.modules.fleets.entity.Fleet;
import com.orelse.evmobility.modules.fleets.repository.FleetRepository;
import com.orelse.evmobility.modules.meterreadings.entity.MeterReading;
import com.orelse.evmobility.modules.meterreadings.repository.MeterReadingRepository;
import com.orelse.evmobility.modules.notifications.service.NotificationService;
import com.orelse.evmobility.modules.sessions.entity.ChargingSession;
import com.orelse.evmobility.modules.sessions.entity.IdempotencyKey;
import com.orelse.evmobility.modules.sessions.entity.SessionCommand;
import com.orelse.evmobility.modules.sessions.entity.SessionStatusHistory;
import com.orelse.evmobility.modules.sessions.entity.enums.AuthMethod;
import com.orelse.evmobility.modules.sessions.entity.enums.SessionStatus;
import com.orelse.evmobility.modules.sessions.entity.enums.StopReason;
import com.orelse.evmobility.modules.sessions.repository.ChargingSessionRepository;
import com.orelse.evmobility.modules.sessions.repository.IdempotencyKeyRepository;
import com.orelse.evmobility.modules.sessions.repository.SessionCommandRepository;
import com.orelse.evmobility.modules.sessions.repository.SessionStatusHistoryRepository;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.entity.enums.SiteStatus;
import com.orelse.evmobility.modules.vehicles.entity.Vehicle;
import com.orelse.evmobility.modules.vehicles.repository.VehicleRepository;
import com.orelse.evmobility.security.AccessControlService;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * The only class that changes {@code charging_sessions.status} (V3 §6). A CMS command acceptance never
 * means charging started or stopped: IN_PROGRESS and COMPLETED are set only from CMS events.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SessionLifecycleService {

    public static final List<SessionStatus> OPEN = List.of(SessionStatus.REQUESTED, SessionStatus.STARTING,
            SessionStatus.START_PENDING, SessionStatus.IN_PROGRESS, SessionStatus.STOPPING, SessionStatus.STOP_PENDING);
    private static final List<SessionStatus> AWAITING_START = List.of(SessionStatus.REQUESTED, SessionStatus.STARTING, SessionStatus.START_PENDING);

    private final ChargingSessionRepository sessionRepository;
    private final ConnectorRepository connectorRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;
    private final FleetRepository fleetRepository;
    private final MeterReadingRepository meterReadingRepository;
    private final SessionCommandRepository commandRepository;
    private final SessionStatusHistoryRepository historyRepository;
    private final IdempotencyKeyRepository idempotencyRepository;
    private final CmsClient cmsClient;
    private final AvailabilityResolver availabilityResolver;
    private final TariffResolver tariffResolver;
    private final LinkHealthService linkHealth;
    private final DriverTokenService driverTokenService;
    private final FinanceUsageService financeUsageService;
    private final AccessControlService accessControlService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    @Value("${app.charging.one-open-session-per-driver:true}")
    private boolean oneOpenSessionPerDriver = true;

    public record StartCommand(UUID connectorId, UUID vehicleId, UUID fleetId, AuthMethod authMethod,
                               String idempotencyKey, boolean driverChannel) { }

    // ------------------------------------------------------------------ driver / operator requests

    @Transactional
    public ChargingSession requestStart(StartCommand cmd, UserPrincipal actor) {
        if (cmd.idempotencyKey() != null) {
            Optional<ChargingSession> previous = replay(actor.getId(), cmd.idempotencyKey(), "SESSION_START");
            if (previous.isPresent()) return previous.get();
        }
        Connector connector = connectorRepository.findByIdForUpdate(cmd.connectorId())
                .orElseThrow(() -> new ResourceNotFoundException("Connector", "id", cmd.connectorId()));
        Charger charger = connector.getCharger();
        Site site = charger.getStation() != null ? charger.getStation().getSite() : null;

        if (cmd.driverChannel()) {
            if (site == null || site.getStatus() != SiteStatus.ACTIVE || !Boolean.TRUE.equals(site.getIsPublic())) {
                throw new ResourceNotFoundException("Connector", "id", cmd.connectorId());
            }
        } else {
            accessControlService.assertChargerAccess(charger);
        }
        if (site != null && site.getStatus() != SiteStatus.ACTIVE) {
            throw new BadRequestException("Charging is not available at this site (site status " + site.getStatus() + ").");
        }

        User user = userRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", actor.getId()));

        Vehicle vehicle = null;
        if (cmd.vehicleId() != null) {
            vehicle = vehicleRepository.findById(cmd.vehicleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle", "id", cmd.vehicleId()));
            accessControlService.assertVehicleAccess(vehicle);
        } else if (cmd.driverChannel()) {
            throw new BadRequestException("Select one of your vehicles to start charging.");
        }
        if (vehicle != null && !VehicleCompatibility.supports(vehicle, connector.getType())) {
            throw new BadRequestException("Vehicle " + vehicle.getLicensePlate() + " does not support connector type " + connector.getType() + ".");
        }

        Fleet fleet = null;
        if (cmd.fleetId() != null) {
            fleet = fleetRepository.findById(cmd.fleetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Fleet", "id", cmd.fleetId()));
            accessControlService.assertFleetAccess(fleet);
        } else if (!cmd.driverChannel() && accessControlService.isFleetScoped(actor)) {
            throw new AccessDeniedException("Fleet Managers must associate sessions with an assigned fleet.");
        }

        boolean connectorBusy = !sessionRepository.findByConnectorAndStatuses(connector.getId(), OPEN).isEmpty();
        AvailabilityResolver.Display display = availabilityResolver.resolve(connector, connectorBusy, linkHealth.state(LinkHealthService.CMS));
        if (display != AvailabilityResolver.Display.AVAILABLE) {
            throw new ConflictException(availabilityMessage(display));
        }
        if (cmd.driverChannel() && oneOpenSessionPerDriver && sessionRepository.existsByUserAndStatuses(user.getId(), OPEN)) {
            throw new ConflictException("You already have a charging session in progress.");
        }

        Instant now = Instant.now();
        Optional<TariffReference> tariff = tariffResolver.effective(connector, now);
        if (cmd.driverChannel() && tariff.isEmpty()) {
            throw new ConflictException("This connector has no published price, so charging cannot be started from the app.");
        }

        String idTag = driverTokenService.appIdTag(user.getId());
        ChargingSession session = ChargingSession.builder()
                .sessionCode("SES-" + now.toEpochMilli() + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase())
                .charger(charger).connector(connector).user(user).vehicle(vehicle).fleet(fleet)
                .authMethod(cmd.authMethod() != null ? cmd.authMethod() : AuthMethod.APP_REMOTE)
                .status(SessionStatus.REQUESTED)
                .initiatedBy("ORELSE")
                .startRequestedAt(now)
                .cmsIdTag(idTag)
                .tariffCode(tariff.map(TariffReference::getTariffCode).orElse(null))
                .tariffRatePerKwh(tariff.map(TariffReference::getEnergyRatePerKwh).orElse(null))
                .tariffCurrency(tariff.map(TariffReference::getCurrency).orElse(null))
                .build();
        session = sessionRepository.saveAndFlush(session);
        history(session, null, SessionStatus.REQUESTED, cmd.driverChannel() ? "DRIVER" : "OPERATOR", "Start requested");
        if (cmd.idempotencyKey() != null) remember(actor.getId(), cmd.idempotencyKey(), "SESSION_START", session.getId());

        SessionCommand command = commandRepository.save(SessionCommand.builder().sessionId(session.getId())
                .commandType("START").status("PENDING").requestedBy(actor.getId()).sentAt(now).build());
        CmsCommandResult result;
        try {
            result = cmsClient.remoteStartTransaction(charger.getCmsChargerId(), connector.getConnectorIndex(), idTag);
        } catch (RuntimeException ex) {
            // Outcome unknown: never assume success. The watchdog fails it after the start timeout
            // unless a CMS START event arrives (which then revives it).
            log.warn("Remote start outcome unknown for session {}: {}", session.getSessionCode(), ex.getClass().getSimpleName());
            linkHealth.error(LinkHealthService.CMS, "Remote start: " + ex.getClass().getSimpleName());
            finishCommand(command, "UNKNOWN", null, "No response from CMS");
            session.setFailureReason("START_COMMAND_OUTCOME_UNKNOWN");
            audit("SESSION_START_REQUESTED", session, "UNKNOWN", "Remote start sent; CMS response unknown");
            return sessionRepository.save(session);
        }
        linkHealth.outboundOk(LinkHealthService.CMS);
        if (result == null || !result.isAccepted()) {
            String reason = result != null && result.getStatusMessage() != null ? result.getStatusMessage() : "Rejected";
            finishCommand(command, "REJECTED", null, reason);
            session.setFailureReason("START_REJECTED");
            transition(session, SessionStatus.FAILED, "CMS_EVENT", "CMS rejected remote start: " + reason);
            notifyFailure(session, "Charging could not start: " + session.getSessionCode(), "The charger rejected the start command.");
            audit("SESSION_START_REJECTED", session, "FAILURE", reason);
            return sessionRepository.save(session);
        }
        finishCommand(command, "ACCEPTED", result.getTransactionId(), result.getStatusMessage());
        if (result.getTransactionId() != null) session.setCmsSessionReference(result.getTransactionId());
        transition(session, SessionStatus.START_PENDING, "CMS_EVENT", "Start command accepted; waiting for the CMS start event");
        audit("SESSION_START_REQUESTED", session, "SUCCESS", "Remote start accepted by CMS on " + charger.getCmsChargerId()
                + "; charging is confirmed only by the CMS start event");
        return sessionRepository.save(session);
    }

    @Transactional
    public ChargingSession requestStop(UUID sessionId, StopReason reason, String idempotencyKey, UserPrincipal actor, boolean driverChannel) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        if (driverChannel) {
            if (session.getUser() == null || !session.getUser().getId().equals(actor.getId())) {
                throw new ResourceNotFoundException("ChargingSession", "id", sessionId);
            }
        } else {
            accessControlService.assertSessionAccess(session);
        }
        if (session.getStatus() == SessionStatus.STOP_PENDING || session.getStatus() == SessionStatus.STOPPING) {
            return session; // already requested: idempotent
        }
        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw new ConflictException("Charging can only be stopped while it is in progress (current status " + session.getStatus() + ").");
        }
        Instant now = Instant.now();
        SessionCommand command = commandRepository.save(SessionCommand.builder().sessionId(session.getId())
                .commandType("STOP").status("PENDING").requestedBy(actor.getId()).sentAt(now).build());
        session.setStopRequestedAt(now);
        if (reason != null) session.setStopReason(reason);
        CmsCommandResult result;
        try {
            result = cmsClient.remoteStopTransaction(session.getCharger().getCmsChargerId(), session.getCmsSessionReference());
        } catch (RuntimeException ex) {
            linkHealth.error(LinkHealthService.CMS, "Remote stop: " + ex.getClass().getSimpleName());
            finishCommand(command, "UNKNOWN", null, "No response from CMS");
            transition(session, SessionStatus.STOP_PENDING, driverChannel ? "DRIVER" : "OPERATOR",
                    "Stop sent; CMS response unknown. Waiting for the CMS stop event");
            audit("SESSION_STOP_REQUESTED", session, "UNKNOWN", "Remote stop sent; CMS response unknown");
            return sessionRepository.save(session);
        }
        linkHealth.outboundOk(LinkHealthService.CMS);
        if (result == null || !result.isAccepted()) {
            String msg = result != null && result.getStatusMessage() != null ? result.getStatusMessage() : "Rejected";
            finishCommand(command, "REJECTED", null, msg);
            session.setStopRequestedAt(null);
            audit("SESSION_STOP_REJECTED", session, "FAILURE", msg);
            sessionRepository.save(session);
            throw new ConflictException("The charger rejected the stop command (" + msg + "). Charging continues; try again or use the charger's stop button.");
        }
        finishCommand(command, "ACCEPTED", result.getTransactionId(), result.getStatusMessage());
        transition(session, SessionStatus.STOP_PENDING, driverChannel ? "DRIVER" : "OPERATOR",
                "Stop command accepted; waiting for the CMS stop event");
        audit("SESSION_STOP_REQUESTED", session, "SUCCESS", "Remote stop accepted by CMS; completion awaits the CMS stop event");
        return sessionRepository.save(session);
    }

    /** Operator resolution of a NEEDS_RECONCILIATION session (V3 §6.3). */
    @Transactional
    public ChargingSession reconcile(UUID sessionId, String outcome, BigDecimal stopMeterKwh, String note) {
        ChargingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("ChargingSession", "id", sessionId));
        accessControlService.assertSessionAccess(session);
        if (session.getStatus() != SessionStatus.NEEDS_RECONCILIATION) {
            throw new ConflictException("Only sessions that need reconciliation can be resolved here.");
        }
        if (note == null || note.isBlank()) throw new BadRequestException("A reconciliation note is required.");
        if ("COMPLETED".equalsIgnoreCase(outcome)) {
            if (stopMeterKwh != null) session.setStopMeterKwh(stopMeterKwh);
            BigDecimal energy = computeEnergy(session);
            if (energy == null) throw new BadRequestException("Energy cannot be determined: provide the stop meter reading from the CMS.");
            session.setTotalEnergyKwh(energy);
            session.setEstimatedAmount(TariffResolver.estimate(energy, session.getTariffRatePerKwh()));
            if (session.getStopTime() == null) session.setStopTime(Instant.now());
            transition(session, SessionStatus.COMPLETED, "OPERATOR", "Reconciled as completed: " + note);
            ChargingSession saved = sessionRepository.save(session);
            financeUsageService.prepareUsage(saved);
            audit("SESSION_RECONCILED", saved, "SUCCESS", "Completed; energy=" + energy + " kWh; " + note);
            return saved;
        } else if ("FAILED".equalsIgnoreCase(outcome)) {
            session.setFailureReason("RECONCILED_FAILED");
            transition(session, SessionStatus.FAILED, "OPERATOR", "Reconciled as failed: " + note);
            audit("SESSION_RECONCILED", session, "SUCCESS", "Failed; " + note);
            return sessionRepository.save(session);
        }
        throw new BadRequestException("Outcome must be COMPLETED or FAILED.");
    }

    // ------------------------------------------------------------------ CMS events

    @Transactional
    public void onStartConfirmed(String cmsChargerId, Integer connectorIndex, String txId, BigDecimal meterStart, Instant at, String idTag) {
        Optional<Connector> connectorOpt = connectorRepository.findByCmsChargerIdAndIndex(cmsChargerId, connectorIndex);
        ChargingSession session = (txId != null ? sessionRepository.findByCmsSessionReference(txId) : Optional.<ChargingSession>empty())
                .or(() -> connectorOpt.flatMap(c -> sessionRepository.findByConnectorAndStatuses(c.getId(), AWAITING_START).stream().findFirst()))
                // Late start for a session the watchdog already timed out on this connector (same id tag when the CMS sends one).
                .or(() -> connectorOpt.flatMap(c -> sessionRepository.findByConnectorAndStatuses(c.getId(), List.of(SessionStatus.FAILED)).stream()
                        .filter(s -> "START_TIMEOUT".equals(s.getFailureReason()))
                        .filter(s -> idTag == null || idTag.equals(s.getCmsIdTag()))
                        .filter(s -> s.getStartRequestedAt() != null && s.getStartRequestedAt().isAfter(at.minus(Duration.ofMinutes(30))))
                        .max(Comparator.comparing(ChargingSession::getStartRequestedAt))))
                .orElse(null);

        if (session == null) {
            Optional<UUID> userId = driverTokenService.resolveUser(idTag);
            if (connectorOpt.isEmpty() || userId.isEmpty()) {
                throw new UnmatchedCmsEventException("CMS START for an unknown " + (connectorOpt.isEmpty() ? "connector" : "id tag")
                        + "; needs operator review");
            }
            Connector connector = connectorOpt.get();
            User user = userRepository.findById(userId.get()).orElseThrow();
            Optional<TariffReference> tariff = tariffResolver.effective(connector, at);
            session = sessionRepository.save(ChargingSession.builder()
                    .sessionCode("SES-" + at.toEpochMilli() + "-L").charger(connector.getCharger()).connector(connector).user(user)
                    .authMethod(AuthMethod.RFID).status(SessionStatus.REQUESTED).initiatedBy("CMS_LOCAL").cmsIdTag(idTag)
                    .tariffCode(tariff.map(TariffReference::getTariffCode).orElse(null))
                    .tariffRatePerKwh(tariff.map(TariffReference::getEnergyRatePerKwh).orElse(null))
                    .tariffCurrency(tariff.map(TariffReference::getCurrency).orElse(null))
                    .build());
            history(session, null, SessionStatus.REQUESTED, "CMS_EVENT", "Session started locally at the charger");
        }

        if (session.getStatus() == SessionStatus.IN_PROGRESS || session.getStartConfirmedAt() != null) {
            return; // duplicate or already applied
        }
        boolean revived = session.getStatus() == SessionStatus.FAILED;
        if (revived && !"START_TIMEOUT".equals(session.getFailureReason())) {
            return; // a rejected start is final
        }
        if (!AWAITING_START.contains(session.getStatus()) && !revived) {
            return;
        }
        if (txId != null) session.setCmsSessionReference(txId);
        session.setStartConfirmedAt(at);
        session.setStartTime(at);
        session.setStartMeterKwh(meterStart);
        session.setLastEventAt(at);
        session.setFailureReason(null);
        session.setTotalEnergyKwh(BigDecimal.ZERO);
        transition(session, SessionStatus.IN_PROGRESS, "CMS_EVENT", revived
                ? "Late CMS start event revived a session that had timed out" : "CMS confirmed charging started");
        ChargingSession saved = sessionRepository.save(session);
        if (revived) {
            notifyFailure(saved, "Late start confirmation: " + saved.getSessionCode(),
                    "The CMS confirmed a start after the session had timed out. The session is in progress again; please review.");
        }
        auditSystem("SESSION_START_CONFIRMED", saved, "CMS start event" + (revived ? " (late, revived)" : ""));
    }

    @Transactional
    public void onMeterValues(String cmsChargerId, Integer connectorIndex, String txId, Instant at,
                              BigDecimal energyMeterKwh, BigDecimal powerKw, BigDecimal amps, BigDecimal volts, BigDecimal soc) {
        Optional<Connector> connectorOpt = connectorRepository.findByCmsChargerIdAndIndex(cmsChargerId, connectorIndex);
        if (connectorOpt.isEmpty()) return;
        Connector connector = connectorOpt.get();
        ChargingSession session = (txId != null ? sessionRepository.findByCmsSessionReference(txId) : Optional.<ChargingSession>empty())
                .or(() -> sessionRepository.findByConnectorAndStatuses(connector.getId(), List.of(SessionStatus.IN_PROGRESS, SessionStatus.STOP_PENDING)).stream().findFirst())
                .orElse(null);
        if (session == null) return;
        if (session.getStatus() != SessionStatus.IN_PROGRESS && session.getStatus() != SessionStatus.STOP_PENDING
                && session.getStatus() != SessionStatus.STOPPING) {
            return; // readings before the start event (or after completion) do not advance anything
        }
        if (energyMeterKwh == null || at == null || meterReadingRepository.existsBySessionIdAndRecordedAt(session.getId(), at)) {
            return;
        }
        meterReadingRepository.save(MeterReading.builder().session(session).charger(connector.getCharger()).connector(connector)
                .recordedAt(at).energyMeterKwh(energyMeterKwh).activePowerKw(powerKw != null ? powerKw : BigDecimal.ZERO)
                .currentAmperage(amps).voltage(volts).socPercent(soc).build());

        boolean newer = session.getLastEventAt() == null || at.isAfter(session.getLastEventAt());
        if (!newer) return; // stored, but out-of-order readings never move live values backwards
        session.setLastEventAt(at);
        session.setTelemetryStale(false);
        if (powerKw != null) {
            session.setLivePowerKw(powerKw);
            if (session.getPeakPowerKw() == null || powerKw.compareTo(session.getPeakPowerKw()) > 0) session.setPeakPowerKw(powerKw);
        }
        if (soc != null) session.setFinalSocPercent(soc);
        if (session.getStartMeterKwh() != null) {
            BigDecimal energy = energyMeterKwh.subtract(session.getStartMeterKwh()).max(BigDecimal.ZERO);
            session.setTotalEnergyKwh(energy);
            session.setEstimatedAmount(TariffResolver.estimate(energy, session.getTariffRatePerKwh()));
        }
        sessionRepository.save(session);
    }

    @Transactional
    public void onStopConfirmed(String cmsChargerId, Integer connectorIndex, String txId, BigDecimal meterStop, Instant at, StopReason reason) {
        ChargingSession session = (txId != null ? sessionRepository.findByCmsSessionReference(txId) : Optional.<ChargingSession>empty())
                .or(() -> connectorRepository.findByCmsChargerIdAndIndex(cmsChargerId, connectorIndex)
                        .flatMap(c -> sessionRepository.findByConnectorAndStatuses(c.getId(), List.of(SessionStatus.IN_PROGRESS, SessionStatus.STOP_PENDING)).stream().findFirst()))
                .orElseThrow(() -> new UnmatchedCmsEventException("CMS STOP for an unknown transaction; needs operator review"));

        if (session.getStatus() == SessionStatus.COMPLETED || session.getStopConfirmedAt() != null) return; // duplicate
        if (AWAITING_START.contains(session.getStatus())) {
            session.setStopMeterKwh(meterStop);
            session.setStopConfirmedAt(at);
            session.setFailureReason("STOP_BEFORE_START");
            transition(session, SessionStatus.NEEDS_RECONCILIATION, "CMS_EVENT", "CMS stop event arrived before any start confirmation");
            notifyFailure(sessionRepository.save(session), "Session needs reconciliation: " + session.getSessionCode(),
                    "A stop event arrived before a start confirmation.");
            return;
        }
        if (session.getStatus() == SessionStatus.FAILED && !"START_TIMEOUT".equals(session.getFailureReason())) return;

        boolean chargerInitiated = session.getStatus() == SessionStatus.IN_PROGRESS;
        session.setStopConfirmedAt(at);
        session.setStopTime(at);
        session.setLastEventAt(at);
        session.setLivePowerKw(BigDecimal.ZERO);
        if (meterStop != null) session.setStopMeterKwh(meterStop);
        if (reason != null) session.setStopReason(reason);
        else if (session.getStopReason() == null) session.setStopReason(chargerInitiated ? StopReason.OTHER : StopReason.REMOTE);

        BigDecimal energy = computeEnergy(session);
        if (energy == null) {
            session.setFailureReason("ENERGY_UNKNOWN");
            transition(session, SessionStatus.NEEDS_RECONCILIATION, "CMS_EVENT", "Stopped, but energy could not be determined");
            notifyFailure(sessionRepository.save(session), "Session needs reconciliation: " + session.getSessionCode(),
                    "The session stopped but no start meter value was received.");
            return;
        }
        session.setTotalEnergyKwh(energy);
        session.setEstimatedAmount(TariffResolver.estimate(energy, session.getTariffRatePerKwh()));
        transition(session, SessionStatus.COMPLETED, "CMS_EVENT", chargerInitiated
                ? "Charger ended the session (reason " + session.getStopReason() + ")" : "CMS confirmed charging stopped");
        ChargingSession saved = sessionRepository.save(session);
        financeUsageService.prepareUsage(saved);
        notificationService.notifySessionCompleted(saved);
        auditSystem("SESSION_STOP_CONFIRMED", saved, "CMS stop event; energy=" + energy + " kWh" + (chargerInitiated ? "; charger-initiated" : ""));
    }

    // ------------------------------------------------------------------ watchdog (V3 §6.3)

    @Transactional
    public int expireStalledStarts(Duration startTimeout) {
        Instant before = Instant.now().minus(startTimeout);
        int n = 0;
        for (SessionStatus s : AWAITING_START) {
            for (ChargingSession session : sessionRepository.findRequestedBefore(s, before)) {
                session.setFailureReason("START_TIMEOUT");
                transition(session, SessionStatus.FAILED, "SCHEDULER", "No CMS start confirmation within " + startTimeout.toSeconds() + " s");
                sessionRepository.save(session);
                notifyFailure(session, "Charging did not start: " + session.getSessionCode(), "The charger did not confirm the start.");
                auditSystem("SESSION_START_TIMEOUT", session, "No start confirmation");
                n++;
            }
        }
        return n;
    }

    @Transactional
    public int escalateStalledStops(Duration stopTimeout) {
        Instant before = Instant.now().minus(stopTimeout);
        int n = 0;
        for (SessionStatus s : List.of(SessionStatus.STOP_PENDING, SessionStatus.STOPPING)) {
            for (ChargingSession session : sessionRepository.findStopRequestedBefore(s, before)) {
                session.setFailureReason("STOP_TIMEOUT");
                transition(session, SessionStatus.NEEDS_RECONCILIATION, "SCHEDULER",
                        "No CMS stop confirmation within " + stopTimeout.toSeconds() + " s");
                sessionRepository.save(session);
                notifyFailure(session, "Session needs reconciliation: " + session.getSessionCode(),
                        "The charger did not confirm the stop. No usage is sent to Finance until an operator resolves it.");
                auditSystem("SESSION_STOP_TIMEOUT", session, "No stop confirmation");
                n++;
            }
        }
        return n;
    }

    @Transactional
    public int flagSilentTelemetry(Duration silentAfter) {
        Instant before = Instant.now().minus(silentAfter);
        int n = 0;
        for (ChargingSession s : sessionRepository.findByStatusIn(List.of(SessionStatus.IN_PROGRESS))) {
            Instant last = s.getLastEventAt() != null ? s.getLastEventAt() : s.getStartConfirmedAt();
            if (last != null && last.isBefore(before) && !Boolean.TRUE.equals(s.getTelemetryStale())) {
                s.setTelemetryStale(true);
                sessionRepository.save(s);
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ helpers

    public static String availabilityMessage(AvailabilityResolver.Display display) {
        return switch (display) {
            case OCCUPIED -> "This connector is in use.";
            case FAULTED -> "This connector is reporting a fault.";
            case OFFLINE -> "This charger is offline.";
            case UNAVAILABLE -> "This connector is unavailable (maintenance).";
            case STALE -> "Live status for this connector is out of date, so charging cannot be started safely.";
            case UNKNOWN -> "Live status for this connector is unavailable, so charging cannot be started safely.";
            default -> "This connector is not available.";
        };
    }

    private BigDecimal computeEnergy(ChargingSession session) {
        if (session.getStartMeterKwh() != null && session.getStopMeterKwh() != null) {
            return session.getStopMeterKwh().subtract(session.getStartMeterKwh()).max(BigDecimal.ZERO);
        }
        if (session.getStartMeterKwh() != null) {
            return meterReadingRepository.findTopBySessionIdOrderByRecordedAtDesc(session.getId())
                    .map(r -> r.getEnergyMeterKwh().subtract(session.getStartMeterKwh()).max(BigDecimal.ZERO))
                    .orElse(null);
        }
        return null;
    }

    private void transition(ChargingSession session, SessionStatus to, String cause, String detail) {
        SessionStatus from = session.getStatus();
        session.setStatus(to);
        history(session, from, to, cause, detail);
    }

    private void history(ChargingSession session, SessionStatus from, SessionStatus to, String cause, String detail) {
        historyRepository.save(SessionStatusHistory.builder().sessionId(session.getId())
                .fromStatus(from != null ? from.name() : null).toStatus(to.name()).cause(cause)
                .detail(detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail).at(Instant.now()).build());
    }

    private void finishCommand(SessionCommand command, String status, String cmsCommandId, String message) {
        command.setStatus(status);
        command.setCmsCommandId(cmsCommandId);
        command.setResponseAt(Instant.now());
        command.setResponseMessage(message != null && message.length() > 500 ? message.substring(0, 500) : message);
        commandRepository.save(command);
    }

    private Optional<ChargingSession> replay(UUID userId, String key, String endpoint) {
        return idempotencyRepository.findByUserIdAndIdemKeyAndEndpoint(userId, key, endpoint)
                .filter(k -> k.getExpiresAt().isAfter(Instant.now()) && k.getResourceId() != null)
                .flatMap(k -> sessionRepository.findById(k.getResourceId()));
    }

    private void remember(UUID userId, String key, String endpoint, UUID resourceId) {
        if (key.length() > 100) throw new BadRequestException("Idempotency-Key is too long.");
        Instant now = Instant.now();
        idempotencyRepository.save(IdempotencyKey.builder().userId(userId).idemKey(key).endpoint(endpoint)
                .resourceId(resourceId).createdAt(now).expiresAt(now.plus(Duration.ofHours(24))).build());
    }

    private void audit(String action, ChargingSession s, String outcome, String details) {
        auditLogService.logCurrentActor(action, "CHARGING_SESSION", s.getId().toString(), outcome, s.getSessionCode() + ": " + details);
    }

    private void auditSystem(String action, ChargingSession s, String details) {
        auditLogService.logEvent(null, "CMS_GATEWAY", "SYSTEM_INTEGRATION", orgId(s), action, "CHARGING_SESSION",
                s.getId().toString(), "SUCCESS", s.getSessionCode() + ": " + details, null);
    }

    private void notifyFailure(ChargingSession s, String title, String message) {
        Site site = s.getCharger() != null && s.getCharger().getStation() != null ? s.getCharger().getStation().getSite() : null;
        notificationService.notifyIntegrationFailure(orgId(s), site != null ? site.getId() : null,
                s.getFleet() != null ? s.getFleet().getId() : null, s.getUser() != null ? s.getUser().getId() : null,
                "SESSION_VIEW", "CHARGING_SESSION", s.getId().toString(), title, message);
    }

    private static UUID orgId(ChargingSession s) {
        Site site = s.getCharger() != null && s.getCharger().getStation() != null ? s.getCharger().getStation().getSite() : null;
        return site != null && site.getOrganization() != null ? site.getOrganization().getId() : null;
    }

    /** A CMS event that matches no ORELSE session or connector. Recorded for operator review, never guessed. */
    public static class UnmatchedCmsEventException extends RuntimeException {
        public UnmatchedCmsEventException(String message) { super(message); }
    }
}
