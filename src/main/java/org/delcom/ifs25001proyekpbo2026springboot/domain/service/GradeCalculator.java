package org.delcom.ifs25001proyekpbo2026springboot.domain.service;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Grade;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GradeCalculator {
    public static final int MAX_CREDITS = 24;

    private GradeCalculator() {
    }

    public static double finalScore(double assignment, double midterm, double finalExam) {
        return 0.3 * assignment + 0.3 * midterm + 0.4 * finalExam;
    }

    public static double gpa(List<Enrollment> enrollments, Map<Long, Course> coursesById) {
        double totalPoints = 0;
        int totalCredits = 0;
        for (Enrollment e : enrollments) {
            if (!e.graded()) {
                continue;
            }
            Course c = coursesById.get(e.courseId());
            if (c == null) {
                continue;
            }
            totalPoints += e.grade().weight() * c.credits();
            totalCredits += c.credits();
        }
        return totalCredits == 0 ? 0.0 : totalPoints / totalCredits;
    }

    public static int passedCredits(List<Enrollment> enrollments, Map<Long, Course> coursesById) {
        int sum = 0;
        for (Enrollment e : enrollments) {
            if (!e.graded() || e.grade().weight() <= 0) {
                continue;
            }
            Course c = coursesById.get(e.courseId());
            if (c != null) {
                sum += c.credits();
            }
        }
        return sum;
    }

    public static int activeCredits(List<Enrollment> enrollments, Map<Long, Course> coursesById) {
        int sum = 0;
        for (Enrollment e : enrollments) {
            if (e.graded()) {
                continue;
            }
            Course c = coursesById.get(e.courseId());
            if (c != null) {
                sum += c.credits();
            }
        }
        return sum;
    }

    public static String predicate(double ipk) {
        if (ipk <= 0) {
            return "-";
        }
        if (ipk >= 3.5) {
            return "Dengan Pujian";
        }
        if (ipk >= 3.0) {
            return "Sangat Memuaskan";
        }
        if (ipk >= 2.5) {
            return "Memuaskan";
        }
        return "Cukup";
    }

    public static Map<Integer, Double> gpaPerSemester(List<Enrollment> enrollments, Map<Long, Course> coursesById) {
        Map<Integer, List<Enrollment>> bySemester = new LinkedHashMap<>();
        enrollments.stream()
                .filter(Enrollment::graded)
                .filter(e -> coursesById.containsKey(e.courseId()))
                .sorted((a, b) -> Integer.compare(
                        coursesById.get(a.courseId()).semester(),
                        coursesById.get(b.courseId()).semester()))
                .forEach(e -> bySemester
                        .computeIfAbsent(coursesById.get(e.courseId()).semester(), k -> new java.util.ArrayList<>())
                        .add(e));

        Map<Integer, Double> result = new LinkedHashMap<>();
        for (var entry : bySemester.entrySet()) {
            result.put(entry.getKey(), gpa(entry.getValue(), coursesById));
        }
        return result;
    }

    public static Map<String, Integer> gradeDistribution(Collection<Enrollment> enrollments) {
        Map<String, Integer> dist = new LinkedHashMap<>();
        for (Grade g : Grade.values()) {
            dist.put(g.letter(), 0);
        }
        for (Enrollment e : enrollments) {
            if (e.graded()) {
                dist.merge(e.grade().letter(), 1, Integer::sum);
            }
        }
        return dist;
    }
}
