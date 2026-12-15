package com.orelse.evmobility.modules.fleets.entity;

import com.orelse.evmobility.common.BaseEntity;
import com.orelse.evmobility.modules.auth.entity.Organization;
import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.fleets.entity.enums.BillingModel;
import com.orelse.evmobility.modules.fleets.entity.enums.FleetStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "fleets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Fleet extends BaseEntity {

    @Column(name = "fleet_code", nullable = false, unique = true)
    private String fleetCode;

    @Column(name = "company_name", nullable = false)
    private String companyName;

    @Column(name = "tax_registration_no")
    private String taxRegistrationNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_model", nullable = false)
    private BillingModel billingModel;

    @Column(name = "credit_limit", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal creditLimit = BigDecimal.ZERO;

    @Column(name = "current_balance", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal currentBalance = BigDecimal.ZERO;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_user_id", nullable = false)
    private User managerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private FleetStatus status = FleetStatus.ACTIVE;

    @OneToMany(mappedBy = "fleet", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<FleetVehicle> fleetVehicles = new ArrayList<>();
}
