package com.orelse.evmobility.modules.sessions.repository;

import com.orelse.evmobility.modules.sessions.entity.SessionStatusHistory;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface SessionStatusHistoryRepository extends JpaRepository<SessionStatusHistory, UUID> {
    List<SessionStatusHistory> findBySessionIdOrderByAtAsc(UUID sessionId);
}
