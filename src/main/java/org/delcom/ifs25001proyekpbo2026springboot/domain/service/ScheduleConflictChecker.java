package org.delcom.ifs25001proyekpbo2026springboot.domain.service;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ScheduleConflictChecker {
    private ScheduleConflictChecker() {
    }

    public static void ensureNoConflict(
            Schedule candidate,
            Course targetCourse,
            List<Schedule> existingSchedules,
            Map<Long, Course> coursesById
    ) {
        for (Schedule other : existingSchedules) {
            if (Objects.equals(other.id(), candidate.id()) || !other.overlapsTime(candidate)) {
                continue;
            }
            Course otherCourse = coursesById.get(other.courseId());
            String otherCode = otherCourse != null ? otherCourse.code() : String.valueOf(other.courseId());
            if (other.room().equalsIgnoreCase(candidate.room())) {
                throw new DomainValidationException(
                        "Ruang " + candidate.room() + " sudah dipakai " + otherCode + " pada jam tersebut."
                );
            }
            if (otherCourse != null && Objects.equals(otherCourse.lecturerUserId(), targetCourse.lecturerUserId())) {
                throw new DomainValidationException(
                        "Dosen pengampu sudah mengajar " + otherCode + " pada jam tersebut."
                );
            }
        }
    }
}
