package com.orelse.evmobility.modules.sites.repository;

import com.orelse.evmobility.modules.sites.entity.Station;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface StationRepository extends JpaRepository<Station, UUID> {

    Optional<Station> findByStationCode(String stationCode);

    boolean existsByStationCode(String stationCode);

    List<Station> findBySiteId(UUID siteId);

    Page<Station> findBySiteId(UUID siteId, Pageable pageable);
}
