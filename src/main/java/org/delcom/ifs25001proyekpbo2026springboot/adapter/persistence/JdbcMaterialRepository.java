package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.MaterialRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcMaterialRepository implements MaterialRepository {
    private static final String SELECT_COLS = """
            SELECT id, course_id, title, content, author_username, file_original_name, file_key, created_at
            FROM materials
            """;

    private static final RowMapper<Material> MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("created_at");
        return new Material(
                rs.getLong("id"),
                rs.getLong("course_id"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getString("author_username"),
                rs.getString("file_original_name"),
                rs.getString("file_key"),
                ts != null ? ts.toInstant() : Instant.now()
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcMaterialRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Material save(Material m) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO materials (course_id, title, content, author_username, file_original_name, file_key, created_at)
                VALUES (:courseId, :title, :content, :author, :fileName, :fileKey, :createdAt)
                """)
                .param("courseId", m.courseId())
                .param("title", m.title())
                .param("content", m.content())
                .param("author", m.authorUsername())
                .param("fileName", m.fileOriginalName())
                .param("fileKey", m.fileKey())
                .param("createdAt", Timestamp.from(m.createdAt()))
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return new Material(
                key != null ? key.longValue() : m.id(),
                m.courseId(), m.title(), m.content(), m.authorUsername(),
                m.fileOriginalName(), m.fileKey(), m.createdAt()
        );
    }

    @Override
    public Optional<Material> findById(Long id) {
        return jdbcClient.sql(SELECT_COLS + " WHERE id = :id")
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Material> findByCourseNewestFirst(Long courseId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE course_id = :courseId ORDER BY created_at DESC, id DESC")
                .param("courseId", courseId)
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Material> findByCourseIdsNewestFirst(List<Long> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(SELECT_COLS + " WHERE course_id IN (:ids) ORDER BY created_at DESC, id DESC")
                .param("ids", courseIds)
                .query(MAPPER)
                .list();
    }
}
