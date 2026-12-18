package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {
    private static final String COL_ACTION = "action";
    private static final String COL_ACTOR_USERNAME = "actor_username";
    private static final String PARAM_LIMIT = "limit";

    private static final RowMapper<AuditLog> AUDIT_MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("created_at");
        Instant createdAt = ts != null ? ts.toInstant() : Instant.now();
        return new AuditLog(
                rs.getLong("id"),
                rs.getString(COL_ACTION),
                rs.getString(COL_ACTOR_USERNAME),
                rs.getString("actor_role"),
                rs.getString("entity_type"),
                rs.getString("entity_id"),
                rs.getString("detail"),
                createdAt
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcAuditLogRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public AuditLog append(AuditLog entry) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO audit_logs (action, actor_username, actor_role, entity_type, entity_id, detail, created_at)
                VALUES (:action, :actorUsername, :actorRole, :entityType, :entityId, :detail, :createdAt)
                """)
                .param(COL_ACTION, entry.action())
                .param("actorUsername", entry.actorUsername())
                .param("actorRole", entry.actorRole())
                .param("entityType", entry.entityType())
                .param("entityId", entry.entityId())
                .param("detail", entry.detail())
                .param("createdAt", Timestamp.from(entry.createdAt()))
                .update(keyHolder, "id");

        Number key = keyHolder.getKey();
        return new AuditLog(
                key != null ? key.longValue() : entry.id(),
                entry.action(),
                entry.actorUsername(),
                entry.actorRole(),
                entry.entityType(),
                entry.entityId(),
                entry.detail(),
                entry.createdAt()
        );
    }

    @Override
    public List<AuditLog> findRecent(int limit) {
        return jdbcClient.sql("""
                SELECT id, action, actor_username, actor_role, entity_type, entity_id, detail, created_at
                FROM audit_logs
                ORDER BY created_at DESC, id DESC
                LIMIT :limit
                """)
                .param(PARAM_LIMIT, limit)
                .query(AUDIT_MAPPER)
                .list();
    }

    @Override
    public List<AuditLog> findRecentByActor(String username, int limit) {
        return jdbcClient.sql("""
                SELECT id, action, actor_username, actor_role, entity_type, entity_id, detail, created_at
                FROM audit_logs
                WHERE actor_username = :username
                ORDER BY created_at DESC, id DESC
                LIMIT :limit
                """)
                .param("username", username)
                .param(PARAM_LIMIT, limit)
                .query(AUDIT_MAPPER)
                .list();
    }

    @Override
    public List<AuditLog> search(String action, String actor, Instant from, Instant to, int limit, int offset) {
        Map<String, Object> params = new LinkedHashMap<>();
        String where = buildWhere(action, actor, from, to, params);
        params.put(PARAM_LIMIT, limit);
        params.put("offset", offset);

        String sql = "SELECT id, action, actor_username, actor_role, entity_type, entity_id, detail, created_at FROM audit_logs"
                + where + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset";
        JdbcClient.StatementSpec spec = jdbcClient.sql(sql);
        for (var e : params.entrySet()) {
            spec = spec.param(e.getKey(), e.getValue());
        }
        return spec.query(AUDIT_MAPPER).list();
    }

    @Override
    public long count(String action, String actor, Instant from, Instant to) {
        Map<String, Object> params = new LinkedHashMap<>();
        String where = buildWhere(action, actor, from, to, params);
        String sql = "SELECT COUNT(*) FROM audit_logs" + where;
        JdbcClient.StatementSpec spec = jdbcClient.sql(sql);
        for (var e : params.entrySet()) {
            spec = spec.param(e.getKey(), e.getValue());
        }
        Long count = spec.query(Long.class).single();
        return count == null ? 0L : count;
    }

    private String buildWhere(String action, String actor, Instant from, Instant to, Map<String, Object> params) {
        List<String> clauses = new ArrayList<>();
        if (action != null && !action.isBlank()) {
            clauses.add("action = :action");
            params.put(COL_ACTION, action);
        }
        if (actor != null && !actor.isBlank()) {
            clauses.add("LOWER(actor_username) LIKE :actor");
            params.put("actor", "%" + actor.toLowerCase() + "%");
        }
        if (from != null) {
            clauses.add("created_at >= :fromTs");
            params.put("fromTs", Timestamp.from(from));
        }
        if (to != null) {
            clauses.add("created_at <= :toTs");
            params.put("toTs", Timestamp.from(to));
        }
        return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
    }
}
