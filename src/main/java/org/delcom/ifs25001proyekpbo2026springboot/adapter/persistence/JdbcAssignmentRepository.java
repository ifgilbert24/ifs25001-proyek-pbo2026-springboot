package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcAssignmentRepository implements AssignmentRepository {
    private static final String SELECT_COLS = """
            SELECT id, course_id, title, description, due_date, rubric, file_original_name, file_key, created_at
            FROM assignments
            """;

    private static final RowMapper<Assignment> MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("created_at");
        return new Assignment(
                rs.getLong("id"),
                rs.getLong("course_id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getDate("due_date").toLocalDate(),
                rs.getString("rubric"),
                rs.getString("file_original_name"),
                rs.getString("file_key"),
                ts != null ? ts.toInstant() : Instant.now()
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcAssignmentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Assignment save(Assignment a) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO assignments (course_id, title, description, due_date, rubric, file_original_name, file_key, created_at)
                VALUES (:courseId, :title, :description, :dueDate, :rubric, :fileName, :fileKey, :createdAt)
                """)
                .param("courseId", a.courseId())
                .param("title", a.title())
                .param("description", a.description())
                .param("dueDate", Date.valueOf(a.dueDate()))
                .param("rubric", a.rubric())
                .param("fileName", a.fileOriginalName())
                .param("fileKey", a.fileKey())
                .param("createdAt", Timestamp.from(a.createdAt()))
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return new Assignment(
                key != null ? key.longValue() : a.id(),
                a.courseId(), a.title(), a.description(), a.dueDate(), a.rubric(),
                a.fileOriginalName(), a.fileKey(), a.createdAt()
        );
    }

    @Override
    public Optional<Assignment> findById(Long id) {
        return jdbcClient.sql(SELECT_COLS + " WHERE id = :id")
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Assignment> findByCourseOrderByDue(Long courseId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE course_id = :courseId ORDER BY due_date ASC, id ASC")
                .param("courseId", courseId)
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Assignment> findByCourseIdsOrderByDue(List<Long> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(SELECT_COLS + " WHERE course_id IN (:ids) ORDER BY due_date ASC, id ASC")
                .param("ids", courseIds)
                .query(MAPPER)
                .list();
    }
}
