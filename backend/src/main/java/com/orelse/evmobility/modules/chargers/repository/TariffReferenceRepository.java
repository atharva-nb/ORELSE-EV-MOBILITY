package com.orelse.evmobility.modules.chargers.repository;

import com.orelse.evmobility.modules.chargers.entity.TariffReference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TariffReferenceRepository extends JpaRepository<TariffReference, UUID> {

    Optional<TariffReference> findByTariffCode(String tariffCode);

    List<TariffReference> findByIsActiveTrue();
}
