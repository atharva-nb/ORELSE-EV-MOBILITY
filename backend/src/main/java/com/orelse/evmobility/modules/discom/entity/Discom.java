package com.orelse.evmobility.modules.discom.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "discoms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Discom extends BaseEntity {

    @Column(name = "code", nullable = false, length = 30)
    private String code;
    @Column(name = "name", nullable = false, length = 200)
    private String name;
    @Column(name = "legal_name")
    private String legalName;
    @Column(name = "state_code", nullable = false, length = 5)
    private String stateCode;
    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";
    @Column(name = "contact_email")
    private String contactEmail;
    @Column(name = "contact_phone", length = 30)
    private String contactPhone;
    @Column(name = "website")
    private String website;
    @Column(name = "organization_id")
    private UUID organizationId;
}
