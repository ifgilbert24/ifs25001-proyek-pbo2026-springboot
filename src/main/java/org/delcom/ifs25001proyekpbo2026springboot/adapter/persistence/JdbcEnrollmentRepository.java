package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class JdbcEnrollmentRepository implements EnrollmentRepository {
    private static final String COL_GRADED = "graded";
    private static final String PARAM_STUDENT_ID = "studentId";
    private static final String PARAM_COURSE_ID = "courseId";

    private static final String SELECT_COLS = """
            SELECT id, student_user_id, course_id, assignment_score, midterm_score, final_exam_score,
                   graded, enrolled_at, graded_at, graded_by
            FROM enrollments
            """;

    private static final RowMapper<Enrollment> MAPPER = (rs, rowNum) -> {
        BigDecimal a = rs.getBigDecimal("assignment_score");
        BigDecimal m = rs.getBigDecimal("midterm_score");
        BigDecimal f = rs.getBigDecimal("final_exam_score");
        Timestamp enrolledTs = rs.getTimestamp("enrolled_at");
        Timestamp gradedTs = rs.getTimestamp("graded_at");
        return new Enrollment(
                rs.getLong("id"),
                rs.getLong("student_user_id"),
                rs.getLong("course_id"),
                a != null ? a.doubleValue() : null,
                m != null ? m.doubleValue() : null,
                f != null ? f.doubleValue() : null,
                rs.getBoolean(COL_GRADED),
                enrolledTs != null ? enrolledTs.toInstant() : Instant.now(),
                gradedTs != null ? gradedTs.toInstant() : null,
                rs.getString("graded_by")
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcEnrollmentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Enrollment save(Enrollment e) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO enrollments (
                    student_user_id, course_id, assignment_score, midterm_score, final_exam_score,
                    graded, enrolled_at, graded_at, graded_by
                )
                VALUES (
                    :studentId, :courseId, :assignmentScore, :midtermScore, :finalExamScore,
                    :graded, :enrolledAt, :gradedAt, :gradedBy
                )
                """)
                .param(PARAM_STUDENT_ID, e.studentUserId())
                .param(PARAM_COURSE_ID, e.courseId())
                .param("assignmentScore", e.assignmentScore())
                .param("midtermScore", e.midtermScore())
                .param("finalExamScore", e.finalExamScore())
                .param(COL_GRADED, e.graded())
                .param("enrolledAt", Timestamp.from(e.enrolledAt()))
                .param("gradedAt", e.gradedAt() != null ? Timestamp.from(e.gradedAt()) : null)
                .param("gradedBy", e.gradedBy())
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return new Enrollment(
                key != null ? key.longValue() : e.id(),
                e.studentUserId(),
                e.courseId(),
                e.assignmentScore(),
                e.midtermScore(),
                e.finalExamScore(),
                e.graded(),
                e.enrolledAt(),
                e.gradedAt(),
                e.gradedBy()
        );
    }

    @Override
    public Enrollment update(Enrollment e) {
        jdbcClient.sql("""
                UPDATE enrollments
                SET assignment_score = :assignmentScore,
                    midterm_score = :midtermScore,
                    final_exam_score = :finalExamScore,
                    graded = :graded,
                    graded_at = :gradedAt,
                    graded_by = :gradedBy
                WHERE student_user_id = :studentId AND course_id = :courseId
                """)
                .param("assignmentScore", e.assignmentScore())
                .param("midtermScore", e.midtermScore())
                .param("finalExamScore", e.finalExamScore())
                .param(COL_GRADED, e.graded())
                .param("gradedAt", e.gradedAt() != null ? Timestamp.from(e.gradedAt()) : null)
                .param("gradedBy", e.gradedBy())
                .param(PARAM_STUDENT_ID, e.studentUserId())
                .param(PARAM_COURSE_ID, e.courseId())
                .update();
        return e;
    }

    @Override
    public Optional<Enrollment> find(Long studentUserId, Long courseId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE student_user_id = :studentId AND course_id = :courseId")
                .param(PARAM_STUDENT_ID, studentUserId)
                .param(PARAM_COURSE_ID, courseId)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Enrollment> findByStudent(Long studentUserId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE student_user_id = :studentId ORDER BY id ASC")
                .param(PARAM_STUDENT_ID, studentUserId)
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Enrollment> findByCourse(Long courseId) {
        return jdbcClient.sql(SELECT_COLS + " WHERE course_id = :courseId ORDER BY id ASC")
                .param(PARAM_COURSE_ID, courseId)
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Enrollment> findAll() {
        return jdbcClient.sql(SELECT_COLS + " ORDER BY id ASC")
                .query(MAPPER)
                .list();
    }

    @Override
    public Map<Long, Long> countByCourseIds() {
        Map<Long, Long> counts = new LinkedHashMap<>();
        List<Map.Entry<Long, Long>> rows = jdbcClient
                .sql("SELECT course_id, COUNT(*) AS cnt FROM enrollments GROUP BY course_id")
                .query((rs, rowNum) -> Map.entry(rs.getLong("course_id"), rs.getLong("cnt")))
                .list();
        for (Map.Entry<Long, Long> row : rows) {
            counts.put(row.getKey(), row.getValue());
        }
        return counts;
    }

    @Override
    public void delete(Long studentUserId, Long courseId) {
        jdbcClient.sql("DELETE FROM enrollments WHERE student_user_id = :studentId AND course_id = :courseId")
                .param(PARAM_STUDENT_ID, studentUserId)
                .param(PARAM_COURSE_ID, courseId)
                .update();
    }
}
