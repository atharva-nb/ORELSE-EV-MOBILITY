package com.orelse.evmobility.modules.sessions.repository;

import com.orelse.evmobility.modules.sessions.entity.SessionCommand;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface SessionCommandRepository extends JpaRepository<SessionCommand, UUID> {
    List<SessionCommand> findBySessionIdOrderBySentAtAsc(UUID sessionId);
}
