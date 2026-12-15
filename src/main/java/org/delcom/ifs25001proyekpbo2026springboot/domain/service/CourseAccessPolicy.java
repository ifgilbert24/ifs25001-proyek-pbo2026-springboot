package org.delcom.ifs25001proyekpbo2026springboot.domain.service;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class CourseAccessPolicy {
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;

    public CourseAccessPolicy(CourseRepository courseRepository, EnrollmentRepository enrollmentRepository) {
        this.courseRepository = Objects.requireNonNull(courseRepository);
        this.enrollmentRepository = Objects.requireNonNull(enrollmentRepository);
    }

    public List<Course> coursesFor(User actor) {
        List<Course> all = courseRepository.findAllOrdered();
        if (actor.role() == Role.ADMIN) {
            return all;
        }
        if (actor.role() == Role.DOSEN) {
            return all.stream().filter(c -> Objects.equals(c.lecturerUserId(), actor.id())).toList();
        }
        Set<Long> enrolledIds = enrollmentRepository.findByStudent(actor.id()).stream()
                .map(Enrollment::courseId)
                .collect(Collectors.toSet());
        return all.stream().filter(c -> enrolledIds.contains(c.id())).toList();
    }

    public Course check(User actor, Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
        if (actor.role() == Role.ADMIN) {
            return course;
        }
        if (actor.role() == Role.DOSEN && Objects.equals(course.lecturerUserId(), actor.id())) {
            return course;
        }
        if (actor.role() == Role.MAHASISWA && enrollmentRepository.find(actor.id(), courseId).isPresent()) {
            return course;
        }
        throw new ForbiddenActionException("Anda tidak memiliki akses ke mata kuliah ini.");
    }
}
