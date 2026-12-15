package com.orelse.evmobility.modules.discom.service;

import com.orelse.evmobility.common.PageResponse;
import com.orelse.evmobility.exception.BadRequestException;
import com.orelse.evmobility.exception.ConflictException;
import com.orelse.evmobility.exception.ResourceNotFoundException;
import com.orelse.evmobility.modules.audit.service.AuditLogService;
import com.orelse.evmobility.modules.discom.dto.DiscomDtos.*;
import com.orelse.evmobility.modules.discom.entity.*;
import com.orelse.evmobility.modules.discom.repository.*;
import com.orelse.evmobility.modules.sites.entity.Site;
import com.orelse.evmobility.modules.sites.repository.SiteRepository;
import com.orelse.evmobility.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Electricity connections, utility meters, meter readings and consumption (Phase 3).
 *
 * <p>Every read and write resolves the record's organization/site/region and checks it against
 * {@link DiscomScope}: tenant staff see their organization (site-scoped staff: assigned sites),
 * DISCOM officers see their assigned regions, SUPER_ADMIN sees all. Records outside scope are
 * reported as not found.
 */
@Service
@RequiredArgsConstructor
public class ElectricityService {

    public static final int MAX_IMPORT_ROWS = 5000;

    private final ElectricityConnectionRepository connectionRepository;
    private final UtilityMeterRepository meterRepository;
    private final UtilityMeterReadingRepository readingRepository;
    private final DiscomRegionRepository regionRepository;
    private final SiteRepository siteRepository;
    private final DiscomMasterService master;
    private final DiscomScope scope;
    private final AuditLogService auditLogService;

    // ---------------------------------------------------------------- connections

    @Transactional(readOnly = true)
    public PageResponse<ConnectionResponse> list(UUID discomId, String status, String query, int page, int size) {
        Specification<ElectricityConnection> spec = scope.filter(scope.current());
        if (discomId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("discomId"), discomId));
        }
        if (status != null && !status.isBlank()) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("status"), status));
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((r, q, cb) -> cb.like(cb.lower(r.get("consumerNumber")), like));
        }
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                org.springframework.data.domain.Sort.by("consumerNumber"));
        Page<ConnectionResponse> result = connectionRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public ConnectionResponse get(UUID id) {
        return toResponse(readable(id));
    }

    public ElectricityConnection readable(UUID id) {
        ElectricityConnection c = connectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Electricity connection", "id", id));
        scope.require(c.getOrganizationId(), c.getSiteId(), c.getRegionId(), "Electricity connection", id);
        return c;
    }

    @Transactional
    public ConnectionResponse create(ConnectionRequest body) {
        UserPrincipal p = scope.principal();
        master.existingDiscom(body.discomId());
        UUID orgId = p.isSuperAdmin() ? body.organizationId() : p.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException(p.isSuperAdmin()
                    ? "organizationId is required (the tenant that holds this electricity connection)."
                    : "Your account is not associated with an organization.");
        }
        if (!p.isSuperAdmin() && body.organizationId() != null && !body.organizationId().equals(orgId)) {
            throw new org.springframework.security.access.AccessDeniedException("Cross-organization access is denied.");
        }
        Site site = resolveSite(body.siteId(), orgId);
        scope.requireTenantWrite(orgId, site != null ? site.getId() : null);
        if (body.regionId() != null) {
            master.regionOf(body.discomId(), body.regionId());
        }
        validateCodesAndLoad(body.discomId(), body.connectionTypeCode(), body.consumerCategoryCode(), body.phase(),
                body.sanctionedLoadKw(), body.contractDemandKva());
        String consumerNumber = body.consumerNumber().trim();
        if (connectionRepository.existsByDiscomIdAndConsumerNumber(body.discomId(), consumerNumber)) {
            throw new ConflictException("Consumer number " + consumerNumber + " is already registered for this DISCOM.");
        }
        ElectricityConnection c = connectionRepository.save(ElectricityConnection.builder()
                .discomId(body.discomId()).regionId(body.regionId()).organizationId(orgId)
                .siteId(site != null ? site.getId() : null).consumerNumber(consumerNumber)
                .connectionTypeCode(body.connectionTypeCode()).consumerCategoryCode(body.consumerCategoryCode())
                .supplyVoltageKv(body.supplyVoltageKv()).phase(body.phase()).sanctionedLoadKw(body.sanctionedLoadKw())
                .contractDemandKva(body.contractDemandKva()).status("APPLIED").appliedOn(body.appliedOn()).build());
        audit("ELECTRICITY_CONNECTION_CREATED", "ELECTRICITY_CONNECTION", c.getId(),
                "discom=" + c.getDiscomId() + ", consumer=" + consumerNumber + ", org=" + orgId);
        return toResponse(c);
    }

    @Transactional
    public ConnectionResponse update(UUID id, ConnectionUpdateRequest body) {
        ElectricityConnection c = readable(id);
        scope.requireTenantWrite(c.getOrganizationId(), c.getSiteId());
        if ("CLOSED".equals(c.getStatus())) {
            throw new ConflictException("A closed connection cannot be changed.");
        }
        if (body.siteId() != null && !body.siteId().equals(c.getSiteId())) {
            Site site = resolveSite(body.siteId(), c.getOrganizationId());
            scope.requireTenantWrite(c.getOrganizationId(), site.getId());
            c.setSiteId(site.getId());
        }
        if (body.regionId() != null) {
            master.regionOf(c.getDiscomId(), body.regionId());
            c.setRegionId(body.regionId());
        }
        if (body.connectionTypeCode() != null) c.setConnectionTypeCode(body.connectionTypeCode());
        if (body.consumerCategoryCode() != null) c.setConsumerCategoryCode(body.consumerCategoryCode());
        if (body.supplyVoltageKv() != null) c.setSupplyVoltageKv(body.supplyVoltageKv());
        if (body.phase() != null) c.setPhase(body.phase());
        if (body.sanctionedLoadKw() != null) c.setSanctionedLoadKw(body.sanctionedLoadKw());
        if (body.contractDemandKva() != null) c.setContractDemandKva(body.contractDemandKva());
        if (body.appliedOn() != null) c.setAppliedOn(body.appliedOn());
        if (body.energizedOn() != null) c.setEnergizedOn(body.energizedOn());
        validateCodesAndLoad(c.getDiscomId(), c.getConnectionTypeCode(), c.getConsumerCategoryCode(), c.getPhase(),
                c.getSanctionedLoadKw(), c.getContractDemandKva());
        if (c.getEnergizedOn() != null && c.getAppliedOn() != null && c.getEnergizedOn().isBefore(c.getAppliedOn())) {
            throw new BadRequestException("energizedOn cannot be before appliedOn.");
        }
        String before = c.getStatus();
        if (body.status() != null && !body.status().equals(before)) {
            assertStatusTransition(before, body.status(), c);
            c.setStatus(body.status());
        }
        connectionRepository.save(c);
        audit("ELECTRICITY_CONNECTION_UPDATED", "ELECTRICITY_CONNECTION", id, "status " + before + " -> " + c.getStatus()
                + ", sanctionedLoadKw=" + c.getSanctionedLoadKw() + ", contractDemandKva=" + c.getContractDemandKva());
        return toResponse(c);
    }

    private static final Map<String, Set<String>> CONNECTION_TRANSITIONS = Map.of(
            "APPLIED", Set.of("ACTIVE", "CLOSED"),
            "ACTIVE", Set.of("DISCONNECTED", "CLOSED"),
            "DISCONNECTED", Set.of("ACTIVE", "CLOSED"),
            "CLOSED", Set.of());

    private void assertStatusTransition(String from, String to, ElectricityConnection c) {
        if (!CONNECTION_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new BadRequestException("A connection cannot move from " + from + " to " + to + ".");
        }
        if ("ACTIVE".equals(to) && c.getEnergizedOn() == null) {
            throw new BadRequestException("Set energizedOn before marking the connection ACTIVE.");
        }
    }

    private Site resolveSite(UUID siteId, UUID orgId) {
        if (siteId == null) {
            return null;
        }
        Site site = siteRepository.findById(siteId).orElseThrow(() -> new BadRequestException("Site " + siteId + " does not exist."));
        UUID siteOrg = site.getOrganization() != null ? site.getOrganization().getId() : null;
        if (!Objects.equals(siteOrg, orgId)) {
            throw new BadRequestException("The site belongs to a different organization than the connection.");
        }
        return site;
    }

    private void validateCodesAndLoad(UUID discomId, String typeCode, String categoryCode, Short phase,
                                      BigDecimal sanctionedKw, BigDecimal contractKva) {
        master.requireActiveCode(discomId, "CONNECTION_TYPE", typeCode);
        master.requireActiveCode(discomId, "CONSUMER_CATEGORY", categoryCode);
        if (phase == null || (phase != 1 && phase != 3)) {
            throw new BadRequestException("phase must be 1 or 3.");
        }
        if (sanctionedKw == null && contractKva == null) {
            throw new BadRequestException("Provide the sanctioned load (kW) or the contract demand (kVA).");
        }
    }

    // ---------------------------------------------------------------- meters

    @Transactional(readOnly = true)
    public List<MeterResponse> meters(UUID connectionId) {
        readable(connectionId);
        return meterRepository.findByConnectionIdOrderByMeterNumberAsc(connectionId).stream().map(this::toResponse).toList();
    }

    /** Meter writes: tenant staff of the owning organization, or DISCOM officers of the region. */
    private void requireMeterWrite(ElectricityConnection c) {
        DiscomScope.Scope s = scope.current();
        if (s.mode() == DiscomScope.Mode.REGIONS) {
            scope.require(c.getOrganizationId(), c.getSiteId(), c.getRegionId(), "Electricity connection", c.getId());
            return;
        }
        scope.requireTenantWrite(c.getOrganizationId(), c.getSiteId());
    }

    @Transactional
    public MeterResponse addMeter(UUID connectionId, MeterRequest body) {
        ElectricityConnection c = readable(connectionId);
        requireMeterWrite(c);
        master.requireActiveCode(c.getDiscomId(), "METER_TYPE", body.meterTypeCode());
        String number = body.meterNumber().trim();
        if (meterRepository.existsByDiscomIdAndMeterNumber(c.getDiscomId(), number)) {
            throw new ConflictException("Meter " + number + " is already registered with this DISCOM.");
        }
        if (body.removedOn() != null && body.installedOn() != null && body.removedOn().isBefore(body.installedOn())) {
            throw new BadRequestException("removedOn cannot be before installedOn.");
        }
        UtilityMeter m = meterRepository.save(UtilityMeter.builder().connectionId(connectionId).discomId(c.getDiscomId())
                .meterNumber(number).meterTypeCode(body.meterTypeCode()).ctRatio(body.ctRatio()).ptRatio(body.ptRatio())
                .multiplyingFactor(body.multiplyingFactor() == null ? BigDecimal.ONE : body.multiplyingFactor())
                .installedOn(body.installedOn()).removedOn(body.removedOn()).build());
        audit("UTILITY_METER_ADDED", "UTILITY_METER", m.getId(), "connection=" + connectionId + ", meter=" + number);
        return toResponse(m);
    }

    @Transactional
    public MeterResponse updateMeter(UUID meterId, MeterRequest body) {
        UtilityMeter m = meterById(meterId);
        ElectricityConnection c = readable(m.getConnectionId());
        requireMeterWrite(c);
        if (!m.getMeterNumber().equals(body.meterNumber().trim())) {
            throw new BadRequestException("The meter number cannot be changed; register a new meter instead.");
        }
        master.requireActiveCode(c.getDiscomId(), "METER_TYPE", body.meterTypeCode());
        m.setMeterTypeCode(body.meterTypeCode());
        m.setCtRatio(body.ctRatio());
        m.setPtRatio(body.ptRatio());
        if (body.multiplyingFactor() != null) m.setMultiplyingFactor(body.multiplyingFactor());
        m.setInstalledOn(body.installedOn());
        m.setRemovedOn(body.removedOn());
        if (m.getRemovedOn() != null && m.getInstalledOn() != null && m.getRemovedOn().isBefore(m.getInstalledOn())) {
            throw new BadRequestException("removedOn cannot be before installedOn.");
        }
        meterRepository.save(m);
        audit("UTILITY_METER_UPDATED", "UTILITY_METER", meterId, "mf=" + m.getMultiplyingFactor() + ", removedOn=" + m.getRemovedOn());
        return toResponse(m);
    }

    private UtilityMeter meterById(UUID meterId) {
        return meterRepository.findById(meterId).orElseThrow(() -> new ResourceNotFoundException("Utility meter", "id", meterId));
    }

    /** Loads a meter whose connection is in the caller's read scope. */
    public UtilityMeter readableMeter(UUID meterId) {
        UtilityMeter m = meterById(meterId);
        ElectricityConnection c = connectionRepository.findById(m.getConnectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Utility meter", "id", meterId));
        scope.require(c.getOrganizationId(), c.getSiteId(), c.getRegionId(), "Utility meter", meterId);
        return m;
    }

    // ---------------------------------------------------------------- readings

    @Transactional(readOnly = true)
    public List<ReadingResponse> readings(UUID meterId, int limit) {
        readableMeter(meterId);
        return readingRepository.findByMeterIdOrderByReadingAtDesc(meterId, PageRequest.of(0, Math.min(Math.max(limit, 1), 500)))
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public ReadingResponse addReading(UUID meterId, ReadingRequest body) {
        UtilityMeter m = readableMeter(meterId);
        requireMeterWrite(readable(m.getConnectionId()));
        String source = body.source() == null ? "MANUAL" : body.source();
        UtilityMeterReading saved = saveReading(m, body.readingAt(), body.kwh(), body.kvah(), body.kvarh(), body.maxDemandKva(), source);
        audit("UTILITY_METER_READING_ADDED", "UTILITY_METER", meterId, "at=" + body.readingAt() + ", kwh=" + body.kwh() + ", source=" + source);
        return toResponse(saved);
    }

    private UtilityMeterReading saveReading(UtilityMeter m, Instant at, BigDecimal kwh, BigDecimal kvah, BigDecimal kvarh,
                                            BigDecimal md, String source) {
        if (at.isAfter(Instant.now().plusSeconds(300))) {
            throw new BadRequestException("Reading time " + at + " is in the future.");
        }
        if (m.getInstalledOn() != null && at.isBefore(m.getInstalledOn().atStartOfDay(java.time.ZoneOffset.UTC).toInstant())) {
            throw new BadRequestException("Reading time " + at + " is before the meter was installed.");
        }
        if (readingRepository.existsByMeterIdAndReadingAtAndSource(m.getId(), at, source)) {
            throw new ConflictException("A " + source + " reading at " + at + " already exists for this meter.");
        }
        readingRepository.findFirstByMeterIdAndReadingAtLessThanOrderByReadingAtDesc(m.getId(), at).ifPresent(prev -> {
            if (kwh.compareTo(prev.getKwh()) < 0) {
                throw new BadRequestException("kWh register " + kwh + " at " + at + " is lower than the earlier reading "
                        + prev.getKwh() + " at " + prev.getReadingAt() + ". Register readings must not decrease; "
                        + "if the meter was replaced, register the new meter.");
            }
        });
        readingRepository.findFirstByMeterIdAndReadingAtGreaterThanOrderByReadingAtAsc(m.getId(), at).ifPresent(next -> {
            if (kwh.compareTo(next.getKwh()) > 0) {
                throw new BadRequestException("kWh register " + kwh + " at " + at + " is higher than the later reading "
                        + next.getKwh() + " at " + next.getReadingAt() + ".");
            }
        });
        return readingRepository.saveAndFlush(UtilityMeterReading.builder().meterId(m.getId()).readingAt(at).kwh(kwh).kvah(kvah)
                .kvarh(kvarh).maxDemandKva(md).source(source).verified(false).enteredBy(scope.principal().getId()).build());
    }

    /**
     * CSV import (header: reading_at,kwh[,kvah,kvarh,max_demand_kva]; reading_at in ISO-8601 with offset).
     * All-or-nothing: any invalid row rejects the whole file and nothing is stored.
     */
    @Transactional
    public ImportResult importReadings(UUID meterId, InputStream csv) {
        UtilityMeter m = readableMeter(meterId);
        requireMeterWrite(readable(m.getConnectionId()));
        List<String[]> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(csv, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) {
                throw new BadRequestException("The CSV file is empty.");
            }
            List<String> columns = Arrays.stream(header.replace("﻿", "").split(",")).map(s -> s.trim().toLowerCase(Locale.ROOT)).toList();
            if (columns.size() < 2 || !columns.get(0).equals("reading_at") || !columns.get(1).equals("kwh")) {
                throw new BadRequestException("The first line must be the header: reading_at,kwh[,kvah,kvarh,max_demand_kva]");
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                rows.add(line.split(",", -1));
                if (rows.size() > MAX_IMPORT_ROWS) {
                    throw new BadRequestException("At most " + MAX_IMPORT_ROWS + " rows can be imported at once.");
                }
            }
        } catch (IOException e) {
            throw new BadRequestException("The CSV file could not be read.");
        }
        if (rows.isEmpty()) {
            throw new BadRequestException("The CSV file has no data rows.");
        }
        record Parsed(int line, Instant at, BigDecimal kwh, BigDecimal kvah, BigDecimal kvarh, BigDecimal md) { }
        List<Parsed> parsed = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            int lineNo = i + 2;
            try {
                Instant at = Instant.parse(r[0].trim());
                BigDecimal kwh = new BigDecimal(r[1].trim());
                BigDecimal kvah = optional(r, 2), kvarh = optional(r, 3), md = optional(r, 4);
                for (BigDecimal v : new BigDecimal[]{kwh, kvah, kvarh, md}) {
                    if (v != null && v.signum() < 0) throw new NumberFormatException("negative value");
                }
                parsed.add(new Parsed(lineNo, at, kwh, kvah, kvarh, md));
            } catch (DateTimeParseException | NumberFormatException | ArrayIndexOutOfBoundsException e) {
                errors.add("Line " + lineNo + ": " + (e instanceof DateTimeParseException
                        ? "reading_at must be ISO-8601, e.g. 2026-12-01T00:00:00Z" : "invalid number (" + e.getMessage() + ")"));
            }
        }
        if (!errors.isEmpty()) {
            throw new BadRequestException("No readings were imported. " + String.join("; ", errors.subList(0, Math.min(errors.size(), 20))));
        }
        parsed.sort(Comparator.comparing(Parsed::at));
        Set<Instant> seen = new HashSet<>();
        for (Parsed p : parsed) {
            if (!seen.add(p.at())) {
                throw new BadRequestException("No readings were imported. Line " + p.line() + ": duplicate reading_at " + p.at() + " in the file.");
            }
        }
        for (Parsed p : parsed) {
            try {
                saveReading(m, p.at(), p.kwh(), p.kvah(), p.kvarh(), p.md(), "CSV");
            } catch (BadRequestException | ConflictException e) {
                // Roll back every row of this file (the transaction is marked rollback-only).
                throw new BadRequestException("No readings were imported. Line " + p.line() + ": " + e.getMessage());
            }
        }
        audit("UTILITY_METER_READINGS_IMPORTED", "UTILITY_METER", meterId, "rows=" + parsed.size() + ", source=CSV");
        return new ImportResult(parsed.size(), List.of());
    }

    private static BigDecimal optional(String[] row, int index) {
        return row.length > index && !row[index].isBlank() ? new BigDecimal(row[index].trim()) : null;
    }

    // ---------------------------------------------------------------- consumption

    @Transactional(readOnly = true)
    public ConsumptionResponse consumption(UUID connectionId, Instant from, Instant to) {
        readable(connectionId);
        if (from == null || to == null || !from.isBefore(to)) {
            throw new BadRequestException("Provide a time range with from before to.");
        }
        BigDecimal total = BigDecimal.ZERO;
        List<MeterConsumption> meters = new ArrayList<>();
        for (UtilityMeter m : meterRepository.findByConnectionIdOrderByMeterNumberAsc(connectionId)) {
            List<UtilityMeterReading> rs = readingRepository.findByMeterIdAndReadingAtBetweenOrderByReadingAtAsc(m.getId(), from, to);
            if (rs.size() < 2) {
                meters.add(new MeterConsumption(m.getId(), m.getMeterNumber(), m.getMultiplyingFactor(),
                        rs.isEmpty() ? null : rs.get(0).getReadingAt(), rs.isEmpty() ? null : rs.get(rs.size() - 1).getReadingAt(),
                        null, null, null, rs.size()));
                continue;
            }
            BigDecimal delta = rs.get(rs.size() - 1).getKwh().subtract(rs.get(0).getKwh());
            BigDecimal kwh = delta.multiply(m.getMultiplyingFactor());
            BigDecimal md = rs.stream().map(UtilityMeterReading::getMaxDemandKva).filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(null);
            total = total.add(kwh);
            meters.add(new MeterConsumption(m.getId(), m.getMeterNumber(), m.getMultiplyingFactor(), rs.get(0).getReadingAt(),
                    rs.get(rs.size() - 1).getReadingAt(), delta, kwh, md, rs.size()));
        }
        return new ConsumptionResponse(connectionId, from, to, total, meters,
                "Consumption = (last register - first register inside the range) x multiplying factor, per meter with at least two readings. "
                        + "Readings are as recorded in ORELSE; they are not fetched from the DISCOM.");
    }

    // ---------------------------------------------------------------- mapping

    private ConnectionResponse toResponse(ElectricityConnection c) {
        Discom d = master.existingDiscom(c.getDiscomId());
        String regionName = c.getRegionId() == null ? null : regionRepository.findById(c.getRegionId()).map(DiscomRegion::getName).orElse(null);
        String siteName = c.getSiteId() == null ? null : siteRepository.findById(c.getSiteId()).map(Site::getName).orElse(null);
        return new ConnectionResponse(c.getId(), c.getDiscomId(), d.getCode(), d.getName(), c.getRegionId(), regionName,
                c.getOrganizationId(), c.getSiteId(), siteName, c.getConsumerNumber(), c.getConnectionTypeCode(),
                c.getConsumerCategoryCode(), c.getSupplyVoltageKv(), c.getPhase(), c.getSanctionedLoadKw(), c.getContractDemandKva(),
                c.getStatus(), c.getAppliedOn(), c.getEnergizedOn(), c.getUpdatedAt());
    }

    private MeterResponse toResponse(UtilityMeter m) {
        ReadingResponse latest = readingRepository.findByMeterIdOrderByReadingAtDesc(m.getId(), PageRequest.of(0, 1))
                .stream().findFirst().map(this::toResponse).orElse(null);
        return new MeterResponse(m.getId(), m.getConnectionId(), m.getMeterNumber(), m.getMeterTypeCode(), m.getCtRatio(),
                m.getPtRatio(), m.getMultiplyingFactor(), m.getInstalledOn(), m.getRemovedOn(), latest);
    }

    private ReadingResponse toResponse(UtilityMeterReading r) {
        return new ReadingResponse(r.getId(), r.getMeterId(), r.getReadingAt(), r.getKwh(), r.getKvah(), r.getKvarh(),
                r.getMaxDemandKva(), r.getSource(), r.getVerified(), r.getEnteredBy());
    }

    private void audit(String action, String type, UUID id, String details) {
        auditLogService.logCurrentActor(action, type, String.valueOf(id), "SUCCESS", details);
    }
}
