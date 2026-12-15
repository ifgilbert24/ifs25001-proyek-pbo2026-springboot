package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository {
    Assignment save(Assignment assignment);

    Optional<Assignment> findById(Long id);

    List<Assignment> findByCourseOrderByDue(Long courseId);

    List<Assignment> findByCourseIdsOrderByDue(List<Long> courseIds);
}
