package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;

import java.util.List;
import java.util.Optional;

public interface CourseRepository {
    Course save(Course course);

    Course update(Course course);

    Optional<Course> findById(Long id);

    Optional<Course> findByCode(String code);

    List<Course> findAllOrdered();

    List<Course> findByLecturer(Long lecturerUserId);

    boolean existsByCode(String code);

    long countByLecturer(Long lecturerUserId);

    void deleteById(Long id);
}
