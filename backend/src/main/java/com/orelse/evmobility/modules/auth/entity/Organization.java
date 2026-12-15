package com.orelse.evmobility.modules.auth.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;

@Entity
@Table(name = "organizations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Organization extends BaseEntity {

    @Column(name = "org_code", nullable = false, unique = true, length = 50)
    private String orgCode;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "description", length = 255)
    private String description;

    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";

    /** PLATFORM, CPO, HOST_BUSINESS, DISCOM or FLEET (see V10 check constraint). */
    @Builder.Default
    @Column(name = "org_type", nullable = false, length = 30)
    private String orgType = "CPO";
}
