package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ScheduleRepository {
    Schedule save(Schedule schedule);

    Schedule update(Schedule schedule);

    Optional<Schedule> findById(Long id);

    List<Schedule> findAllOrdered();

    List<Schedule> findByCourseIds(Collection<Long> courseIds);

    void deleteById(Long id);
}
