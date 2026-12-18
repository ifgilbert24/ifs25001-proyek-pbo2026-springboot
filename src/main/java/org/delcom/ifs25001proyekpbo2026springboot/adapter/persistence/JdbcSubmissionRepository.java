package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcSubmissionRepository implements SubmissionRepository {
    private static final String COL_ATTEMPT = "attempt";
    private static final String COL_STATUS = "status";

    private static final String SELECT_COLS = """
            SELECT id, assignment_id, student_user_id, file_original_name, file_key,
                   submitted_at, attempt, status, ai_score, ai_confidence, ai_breakdown,
                   ai_feedback, ai_graded_at, failure_note, final_score, final_feedback,
                   approved_at, approved_by
            FROM submissions
            """;

    private static final RowMapper<Submission> MAPPER = (rs, rowNum) -> {
        Timestamp subTs = rs.getTimestamp("submitted_at");
        Timestamp aiTs = rs.getTimestamp("ai_graded_at");
        Timestamp appTs = rs.getTimestamp("approved_at");
        BigDecimal aiScore = rs.getBigDecimal("ai_score");
        BigDecimal finalScore = rs.getBigDecimal("final_score");
        return new Submission(
                rs.getLong("id"),
                rs.getLong("assignment_id"),
                rs.getLong("student_user_id"),
                rs.getString("file_original_name"),
                rs.getString("file_key"),
                subTs != null ? subTs.toInstant() : Instant.now(),
                rs.getInt(COL_ATTEMPT),
                SubmissionStatus.valueOf(rs.getString(COL_STATUS)),
                aiScore != null ? aiScore.doubleValue() : null,
                rs.getString("ai_confidence"),
                rs.getString("ai_breakdown"),
                rs.getString("ai_feedback"),
                aiTs != null ? aiTs.toInstant() : null,
                rs.getString("failure_note"),
                finalScore != null ? finalScore.doubleValue() : null,
                rs.getString("final_feedback"),
                appTs != null ? appTs.toInstant() : null,
                rs.getString("approved_by")
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcSubmissionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<Submission> findByAssignmentAndStudent(Long assignmentId, Long studentUserId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE assignment_id = :aid AND student_user_id = :sid")
                .param("aid", assignmentId)
                .param("sid", studentUserId)
                .query(MAPPER)
                .optional();
    }

    @Override
    public Optional<Submission> findById(Long id) {
        return jdbcClient.sql(SELECT_COLS + " WHERE id = :id")
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Submission> findByAssignment(Long assignmentId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE assignment_id = :aid ORDER BY submitted_at ASC")
                .param("aid", assignmentId)
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Submission> findByStudentAndCourse(Long studentUserId, Long courseId) {
        return jdbcClient.sql("""
                SELECT s.id, s.assignment_id, s.student_user_id, s.file_original_name, s.file_key,
                       s.submitted_at, s.attempt, s.status, s.ai_score, s.ai_confidence, s.ai_breakdown,
                       s.ai_feedback, s.ai_graded_at, s.failure_note, s.final_score, s.final_feedback,
                       s.approved_at, s.approved_by
                FROM submissions s
                JOIN assignments a ON a.id = s.assignment_id
                WHERE s.student_user_id = :sid AND a.course_id = :cid
                """)
                .param("sid", studentUserId)
                .param("cid", courseId)
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Submission> findRecentForLecturer(Long lecturerUserId, int limit) {
        return jdbcClient.sql("""
                SELECT s.id, s.assignment_id, s.student_user_id, s.file_original_name, s.file_key,
                       s.submitted_at, s.attempt, s.status, s.ai_score, s.ai_confidence, s.ai_breakdown,
                       s.ai_feedback, s.ai_graded_at, s.failure_note, s.final_score, s.final_feedback,
                       s.approved_at, s.approved_by
                FROM submissions s
                JOIN assignments a ON a.id = s.assignment_id
                JOIN courses c ON c.id = a.course_id
                WHERE c.lecturer_user_id = :lid
                ORDER BY s.submitted_at DESC
                LIMIT :limit
                """)
                .param("lid", lecturerUserId)
                .param("limit", limit)
                .query(MAPPER)
                .list();
    }

    @Override
    public Submission upsertNewAttempt(Long assignmentId, Long studentUserId, StoredFile file, SubmissionStatus initialStatus) {
        Optional<Submission> existing = findByAssignmentAndStudent(assignmentId, studentUserId);
        Instant now = Instant.now();
        if (existing.isPresent()) {
            jdbcClient.sql("""
                    UPDATE submissions
                    SET file_original_name = :fileName,
                        file_key = :fileKey,
                        submitted_at = :now,
                        attempt = attempt + 1,
                        status = :status,
                        ai_score = NULL,
                        ai_confidence = NULL,
                        ai_breakdown = NULL,
                        ai_feedback = NULL,
                        ai_graded_at = NULL,
                        failure_note = NULL,
                        final_score = NULL,
                        final_feedback = NULL,
                        approved_at = NULL,
                        approved_by = NULL
                    WHERE id = :id
                    """)
                    .param("fileName", file.originalName())
                    .param("fileKey", file.storageKey())
                    .param("now", Timestamp.from(now))
                    .param(COL_STATUS, initialStatus.name())
                    .param("id", existing.get().id())
                    .update();
            return findById(existing.get().id()).orElseThrow();
        }

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO submissions (
                    assignment_id, student_user_id, file_original_name, file_key,
                    submitted_at, attempt, status
                )
                VALUES (:aid, :sid, :fileName, :fileKey, :now, 1, :status)
                """)
                .param("aid", assignmentId)
                .param("sid", studentUserId)
                .param("fileName", file.originalName())
                .param("fileKey", file.storageKey())
                .param("now", Timestamp.from(now))
                .param(COL_STATUS, initialStatus.name())
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return findById(key != null ? key.longValue() : null).orElseThrow();
    }

    @Override
    public boolean markAiResult(Long id, int attempt, AiGradeResult result) {
        int updated = jdbcClient.sql("""
                UPDATE submissions
                SET status = 'DRAFT_AI',
                    ai_score = :score,
                    ai_confidence = :confidence,
                    ai_breakdown = :breakdown,
                    ai_feedback = :feedback,
                    ai_graded_at = :now,
                    failure_note = NULL
                WHERE id = :id AND attempt = :attempt AND status = 'SEDANG'
                """)
                .param("score", result.score())
                .param("confidence", result.confidence())
                .param("breakdown", result.breakdown())
                .param("feedback", result.feedback())
                .param("now", Timestamp.from(Instant.now()))
                .param("id", id)
                .param(COL_ATTEMPT, attempt)
                .update();
        return updated > 0;
    }

    @Override
    public boolean markAiFailed(Long id, int attempt, String note) {
        String safeNote;
        if (note == null) {
            safeNote = "Penilaian AI gagal.";
        } else {
            safeNote = note.length() > 500 ? note.substring(0, 497) + "..." : note;
        }
        int updated = jdbcClient.sql("""
                UPDATE submissions
                SET status = 'GAGAL',
                    failure_note = :note
                WHERE id = :id AND attempt = :attempt AND status = 'SEDANG'
                """)
                .param("note", safeNote)
                .param("id", id)
                .param(COL_ATTEMPT, attempt)
                .update();
        return updated > 0;
    }

    @Override
    public void markGrading(Long id) {
        jdbcClient.sql("UPDATE submissions SET status = 'SEDANG', failure_note = NULL WHERE id = :id")
                .param("id", id)
                .update();
    }

    @Override
    public void approve(Long id, double score, String feedback, String approvedBy) {
        jdbcClient.sql("""
                UPDATE submissions
                SET status = 'FINAL',
                    final_score = :score,
                    final_feedback = :feedback,
                    approved_at = :now,
                    approved_by = :approvedBy
                WHERE id = :id
                """)
                .param("score", score)
                .param("feedback", feedback)
                .param("now", Timestamp.from(Instant.now()))
                .param("approvedBy", approvedBy)
                .param("id", id)
                .update();
    }

    @Override
    public long countByStatusForLecturer(SubmissionStatus status, Long lecturerUserId) {
        Long count = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM submissions s
                JOIN assignments a ON a.id = s.assignment_id
                JOIN courses c ON c.id = a.course_id
                WHERE s.status = :status AND c.lecturer_user_id = :lid
                """)
                .param(COL_STATUS, status.name())
                .param("lid", lecturerUserId)
                .query(Long.class)
                .single();
        return count == null ? 0L : count;
    }

    @Override
    public long countByStatusAll(SubmissionStatus status) {
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM submissions WHERE status = :status")
                .param(COL_STATUS, status.name())
                .query(Long.class)
                .single();
        return count == null ? 0L : count;
    }
}
