package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface EnrollmentRepository {
    Enrollment save(Enrollment enrollment);

    Enrollment update(Enrollment enrollment);

    Optional<Enrollment> find(Long studentUserId, Long courseId);

    List<Enrollment> findByStudent(Long studentUserId);

    List<Enrollment> findByCourse(Long courseId);

    List<Enrollment> findAll();

    Map<Long, Long> countByCourseIds();

    void delete(Long studentUserId, Long courseId);
}
