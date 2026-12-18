package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JdbcLecturerRepository implements LecturerRepository {
    private static final String COL_EXPERTISE = "expertise";
    private static final String PARAM_USER_ID = "userId";

    private static final RowMapper<Lecturer> MAPPER = (rs, rowNum) -> new Lecturer(
            rs.getLong("user_id"),
            rs.getString("nidn"),
            rs.getString(COL_EXPERTISE)
    );

    private final JdbcClient jdbcClient;

    public JdbcLecturerRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Lecturer save(Lecturer lecturer) {
        jdbcClient.sql("""
                INSERT INTO lecturers (user_id, nidn, expertise)
                VALUES (:userId, :nidn, :expertise)
                """)
                .param(PARAM_USER_ID, lecturer.userId())
                .param("nidn", lecturer.nidn())
                .param(COL_EXPERTISE, lecturer.expertise())
                .update();
        return lecturer;
    }

    @Override
    public Lecturer update(Lecturer lecturer) {
        jdbcClient.sql("""
                UPDATE lecturers
                SET nidn = :nidn,
                    expertise = :expertise
                WHERE user_id = :userId
                """)
                .param("nidn", lecturer.nidn())
                .param(COL_EXPERTISE, lecturer.expertise())
                .param(PARAM_USER_ID, lecturer.userId())
                .update();
        return lecturer;
    }

    @Override
    public Optional<Lecturer> findByUserId(Long userId) {
        return jdbcClient.sql("SELECT user_id, nidn, expertise FROM lecturers WHERE user_id = :userId")
                .param(PARAM_USER_ID, userId)
                .query(MAPPER)
                .optional();
    }

    @Override
    public Optional<Lecturer> findByNidn(String nidn) {
        return jdbcClient.sql("SELECT user_id, nidn, expertise FROM lecturers WHERE LOWER(nidn) = LOWER(:nidn)")
                .param("nidn", nidn)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Lecturer> findAllOrderByNidn() {
        return jdbcClient.sql("SELECT user_id, nidn, expertise FROM lecturers ORDER BY nidn ASC")
                .query(MAPPER)
                .list();
    }

    @Override
    public boolean existsByNidn(String nidn) {
        Integer count = jdbcClient.sql("SELECT COUNT(*) FROM lecturers WHERE LOWER(nidn) = LOWER(:nidn)")
                .param("nidn", nidn)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }
}
