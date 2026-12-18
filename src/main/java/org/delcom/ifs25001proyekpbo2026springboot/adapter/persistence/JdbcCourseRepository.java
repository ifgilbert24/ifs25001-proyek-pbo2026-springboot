package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JdbcCourseRepository implements CourseRepository {
    private static final String COL_CREDITS = "credits";
    private static final String COL_SEMESTER = "semester";

    private static final RowMapper<Course> MAPPER = (rs, rowNum) -> new Course(
            rs.getLong("id"),
            rs.getString("code"),
            rs.getString("name"),
            rs.getInt(COL_CREDITS),
            rs.getInt(COL_SEMESTER),
            rs.getLong("lecturer_user_id")
    );

    private final JdbcClient jdbcClient;

    public JdbcCourseRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Course save(Course course) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO courses (code, name, credits, semester, lecturer_user_id)
                VALUES (:code, :name, :credits, :semester, :lecturerId)
                """)
                .param("code", course.code())
                .param("name", course.name())
                .param(COL_CREDITS, course.credits())
                .param(COL_SEMESTER, course.semester())
                .param("lecturerId", course.lecturerUserId())
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return new Course(
                key != null ? key.longValue() : course.id(),
                course.code(),
                course.name(),
                course.credits(),
                course.semester(),
                course.lecturerUserId()
        );
    }

    @Override
    public Course update(Course course) {
        jdbcClient.sql("""
                UPDATE courses
                SET code = :code, name = :name, credits = :credits, semester = :semester, lecturer_user_id = :lecturerId
                WHERE id = :id
                """)
                .param("code", course.code())
                .param("name", course.name())
                .param(COL_CREDITS, course.credits())
                .param(COL_SEMESTER, course.semester())
                .param("lecturerId", course.lecturerUserId())
                .param("id", course.id())
                .update();
        return course;
    }

    @Override
    public Optional<Course> findById(Long id) {
        return jdbcClient.sql("SELECT id, code, name, credits, semester, lecturer_user_id FROM courses WHERE id = :id")
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    @Override
    public Optional<Course> findByCode(String code) {
        return jdbcClient.sql("SELECT id, code, name, credits, semester, lecturer_user_id FROM courses WHERE code = :code")
                .param("code", code)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Course> findAllOrdered() {
        return jdbcClient.sql("SELECT id, code, name, credits, semester, lecturer_user_id FROM courses ORDER BY semester ASC, code ASC")
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Course> findByLecturer(Long lecturerUserId) {
        return jdbcClient.sql("SELECT id, code, name, credits, semester, lecturer_user_id FROM courses WHERE lecturer_user_id = :id ORDER BY semester ASC, code ASC")
                .param("id", lecturerUserId)
                .query(MAPPER)
                .list();
    }

    @Override
    public boolean existsByCode(String code) {
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM courses WHERE code = :code")
                .param("code", code)
                .query(Long.class)
                .single();
        return count != null && count > 0;
    }

    @Override
    public long countByLecturer(Long lecturerUserId) {
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM courses WHERE lecturer_user_id = :id")
                .param("id", lecturerUserId)
                .query(Long.class)
                .single();
        return count == null ? 0L : count;
    }

    @Override
    public void deleteById(Long id) {
        jdbcClient.sql("DELETE FROM courses WHERE id = :id")
                .param("id", id)
                .update();
    }
}
