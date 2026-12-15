package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.ScheduleRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Time;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcScheduleRepository implements ScheduleRepository {
    private static final RowMapper<Schedule> MAPPER = (rs, rowNum) -> new Schedule(
            rs.getLong("id"),
            rs.getLong("course_id"),
            rs.getInt("day_of_week"),
            rs.getTime("start_time").toLocalTime(),
            rs.getTime("end_time").toLocalTime(),
            rs.getString("room")
    );

    private final JdbcClient jdbcClient;

    public JdbcScheduleRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Schedule save(Schedule schedule) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO schedules (course_id, day_of_week, start_time, end_time, room)
                VALUES (:courseId, :dayOfWeek, :startTime, :endTime, :room)
                """)
                .param("courseId", schedule.courseId())
                .param("dayOfWeek", schedule.dayOfWeek())
                .param("startTime", Time.valueOf(schedule.startTime()))
                .param("endTime", Time.valueOf(schedule.endTime()))
                .param("room", schedule.room())
                .update(keyHolder, "id");
        Number key = keyHolder.getKey();
        return new Schedule(
                key != null ? key.longValue() : schedule.id(),
                schedule.courseId(),
                schedule.dayOfWeek(),
                schedule.startTime(),
                schedule.endTime(),
                schedule.room()
        );
    }

    @Override
    public Schedule update(Schedule schedule) {
        jdbcClient.sql("""
                UPDATE schedules
                SET course_id = :courseId, day_of_week = :dayOfWeek, start_time = :startTime, end_time = :endTime, room = :room
                WHERE id = :id
                """)
                .param("courseId", schedule.courseId())
                .param("dayOfWeek", schedule.dayOfWeek())
                .param("startTime", Time.valueOf(schedule.startTime()))
                .param("endTime", Time.valueOf(schedule.endTime()))
                .param("room", schedule.room())
                .param("id", schedule.id())
                .update();
        return schedule;
    }

    @Override
    public Optional<Schedule> findById(Long id) {
        return jdbcClient.sql("SELECT id, course_id, day_of_week, start_time, end_time, room FROM schedules WHERE id = :id")
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    @Override
    public List<Schedule> findAllOrdered() {
        return jdbcClient.sql("SELECT id, course_id, day_of_week, start_time, end_time, room FROM schedules ORDER BY day_of_week ASC, start_time ASC")
                .query(MAPPER)
                .list();
    }

    @Override
    public List<Schedule> findByCourseIds(Collection<Long> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("""
                SELECT id, course_id, day_of_week, start_time, end_time, room
                FROM schedules
                WHERE course_id IN (:ids)
                ORDER BY day_of_week ASC, start_time ASC
                """)
                .param("ids", courseIds)
                .query(MAPPER)
                .list();
    }

    @Override
    public void deleteById(Long id) {
        jdbcClient.sql("DELETE FROM schedules WHERE id = :id")
                .param("id", id)
                .update();
    }
}
