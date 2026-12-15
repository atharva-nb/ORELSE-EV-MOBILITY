package com.orelse.evmobility.modules.host.entity;

import com.orelse.evmobility.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "host_document_requirements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HostDocumentRequirement extends BaseEntity {
    @Column(name = "property_type", nullable = false)
    private String propertyType;
    @Column(name = "document_type_code", nullable = false)
    private String documentTypeCode;
    @Column(name = "mandatory", nullable = false)
    private Boolean mandatory;
    @Column(name = "description")
    private String description;
}
