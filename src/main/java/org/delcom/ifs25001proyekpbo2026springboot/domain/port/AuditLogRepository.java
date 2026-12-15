package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository {
    AuditLog append(AuditLog entry);

    List<AuditLog> findRecent(int limit);

    List<AuditLog> findRecentByActor(String username, int limit);

    List<AuditLog> search(String action, String actor, Instant from, Instant to, int limit, int offset);

    long count(String action, String actor, Instant from, Instant to);
}
