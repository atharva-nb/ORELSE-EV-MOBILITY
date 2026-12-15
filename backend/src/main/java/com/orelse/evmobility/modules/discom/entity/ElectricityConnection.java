package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "electricity_connections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ElectricityConnection extends BaseEntity {

    @Column(name = "discom_id", nullable = false)
    private UUID discomId;
    @Column(name = "region_id")
    private UUID regionId;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "site_id")
    private UUID siteId;
    @Column(name = "consumer_number", nullable = false, length = 50)
    private String consumerNumber;
    @Column(name = "connection_type_code", nullable = false, length = 50)
    private String connectionTypeCode;
    @Column(name = "consumer_category_code", nullable = false, length = 50)
    private String consumerCategoryCode;
    @Column(name = "supply_voltage_kv", nullable = false, precision = 8, scale = 3)
    private BigDecimal supplyVoltageKv;
    @Column(name = "phase", nullable = false)
    private Short phase;
    @Column(name = "sanctioned_load_kw", precision = 12, scale = 3)
    private BigDecimal sanctionedLoadKw;
    @Column(name = "contract_demand_kva", precision = 12, scale = 3)
    private BigDecimal contractDemandKva;
    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = "APPLIED";
    @Column(name = "applied_on")
    private LocalDate appliedOn;
    @Column(name = "energized_on")
    private LocalDate energizedOn;
}
