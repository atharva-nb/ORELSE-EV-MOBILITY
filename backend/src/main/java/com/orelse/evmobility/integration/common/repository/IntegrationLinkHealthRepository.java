package com.orelse.evmobility.integration.common.repository;

import com.orelse.evmobility.integration.common.entity.IntegrationLinkHealth;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface IntegrationLinkHealthRepository extends JpaRepository<IntegrationLinkHealth, String> {

}
