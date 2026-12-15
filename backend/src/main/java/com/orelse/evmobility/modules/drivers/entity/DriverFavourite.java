package com.orelse.evmobility.modules.drivers.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "driver_favourites")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverFavourite {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "site_id", nullable = false)
    private UUID siteId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
