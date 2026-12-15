package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudySuggestion;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SuggestionKind;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionRepository;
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
public class JdbcStudySuggestionRepository implements StudySuggestionRepository {
    private static final String SELECT_COLS = """
            SELECT id, student_user_id, course_id, title, kind, topic, keywords, reason, exercise, answer_key, created_at
            FROM study_suggestions
            """;

    private static final RowMapper<StudySuggestion> MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("created_at");
        return new StudySuggestion(
                rs.getLong("id"),
                rs.getLong("student_user_id"),
                rs.getLong("course_id"),
                rs.getString("title"),
                SuggestionKind.valueOf(rs.getString("kind")),
                rs.getString("topic"),
                rs.getString("keywords"),
                rs.getString("reason"),
                rs.getString("exercise"),
                rs.getString("answer_key"),
                ts != null ? ts.toInstant() : Instant.now()
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcStudySuggestionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public StudySuggestion save(StudySuggestion s) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO study_suggestions (
                    student_user_id, course_id, title, kind, topic, keywords, reason, exercise, answer_key, created_at
                )
                VALUES (
                    :studentId, :courseId, :title, :kind, :topic, :keywords, :reason, :exercise, :answerKey, :createdAt
                )
                """)
                .param("studentId", s.studentUserId())
                .param("courseId", s.courseId())
                .param("title", s.title())
                .param("kind", s.kind().name())
                .param("topic", s.topic())
                .param("keywords", s.keywords())
                .param("reason", s.reason())
                .param("exercise", s.exercise())
                .param("answerKey", s.answerKey())
                .param("createdAt", Timestamp.from(s.createdAt()))
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return new StudySuggestion(
                key != null ? key.longValue() : s.id(),
                s.studentUserId(), s.courseId(), s.title(), s.kind(),
                s.topic(), s.keywords(), s.reason(), s.exercise(), s.answerKey(), s.createdAt()
        );
    }

    @Override
    public List<StudySuggestion> findByStudentAndCourse(Long studentUserId, Long courseId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE student_user_id = :sid AND course_id = :cid ORDER BY created_at DESC, id DESC")
                .param("sid", studentUserId)
                .param("cid", courseId)
                .query(MAPPER)
                .list();
    }

    @Override
    public Optional<StudySuggestion> findById(Long id) {
        return jdbcClient.sql(SELECT_COLS + " WHERE id = :id")
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    @Override
    public void deleteById(Long id) {
        jdbcClient.sql("DELETE FROM study_suggestions WHERE id = :id")
                .param("id", id)
                .update();
    }
}
