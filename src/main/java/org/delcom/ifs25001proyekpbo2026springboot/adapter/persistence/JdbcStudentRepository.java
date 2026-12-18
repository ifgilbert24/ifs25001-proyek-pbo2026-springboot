package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JdbcStudentRepository implements StudentRepository {
    private static final String PARAM_ADVISOR_ID = "advisorId";

    private static final RowMapper<Student> MAPPER = (rs, rowNum) -> {
        long advisorRaw = rs.getLong("advisor_user_id");
        Long advisorId = rs.wasNull() ? null : advisorRaw;
        return new Student(
                rs.getLong("user_id"),
                rs.getString("nim"),
                StudyProgram.valueOf(rs.getString("study_program")),
                rs.getInt("entry_year"),
                advisorId
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcStudentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Student save(Student student) {
        jdbcClient.sql("""
                INSERT INTO students (user_id, nim, study_program, entry_year, advisor_user_id)
                VALUES (:userId, :nim, :prodi, :entryYear, :advisorId)
                """)
                .param("userId", student.userId())
                .param("nim", student.nim())
                .param("prodi", student.studyProgram().name())
                .param("entryYear", student.entryYear())
                .param(PARAM_ADVISOR_ID, student.advisorUserId())
                .update();
        return student;
    }

    @Override
    public Student update(Student student) {
        jdbcClient.sql("""
                UPDATE students
                SET nim = :nim,
                    study_program = :prodi,
                    entry_year = :entryYear,
                    advisor_user_id = :advisorId
                WHERE user_id = :userId
                """)
                .param("nim", student.nim())
                .param("prodi", student.studyProgram().name())
                .param("entryYear", student.entryYear())
                .param(PARAM_ADVISOR_ID, student.advisorUserId())
                .param("userId", student.userId())
                .update();
        return student;
    }

    @Override
    public Optional<Student> findByUserId(Long userId) {
        return jdbcClient.sql("SELECT user_id, nim, study_program, entry_year, advisor_user_id FROM students WHERE user_id = :id")
                .param("id", userId)
                .query(MAPPER)
                .optional();
    }

    @Override
    public Optional<Student> findByNim(String nim) {
        return jdbcClient.sql("SELECT user_id, nim, study_program, entry_year, advisor_user_id FROM students WHERE nim = :nim")
                .param("nim", nim)
                .query(MAPPER)
                .optional();
    }

    @Override
    public boolean existsByNim(String nim) {
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM students WHERE nim = :nim")
                .param("nim", nim)
                .query(Long.class)
                .single();
        return count != null && count > 0;
    }

    @Override
    public List<Student> findAllOrderByNim() {
        return jdbcClient.sql("SELECT user_id, nim, study_program, entry_year, advisor_user_id FROM students ORDER BY nim ASC")
                .query(MAPPER)
                .list();
    }

    @Override
    public void setAdvisor(Long studentUserId, Long advisorUserId) {
        jdbcClient.sql("UPDATE students SET advisor_user_id = :advisorId WHERE user_id = :studentId")
                .param(PARAM_ADVISOR_ID, advisorUserId)
                .param("studentId", studentUserId)
                .update();
    }
}
