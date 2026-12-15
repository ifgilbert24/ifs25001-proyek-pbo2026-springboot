package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public record DashboardSummary(
        Role role,
        StudentDashboard student,
        LecturerDashboard lecturer,
        AdminDashboard admin
) {
    public record TodayScheduleItem(
            String courseCode,
            String courseName,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            String lecturerName
    ) {
    }

    public record UpcomingAssignmentItem(
            Long courseId,
            String courseCode,
            String title,
            LocalDate dueDate,
            boolean submitted,
            boolean overdue
    ) {
    }

    public record RecentMaterialItem(
            Long courseId,
            String courseCode,
            String title,
            Instant createdAt
    ) {
    }

    public record PendingCheckItem(
            Long courseId,
            Long assignmentId,
            Long submissionId,
            String title,
            String detail,
            String badgeVariant,
            String badgeLabel
    ) {
    }

    public record RecentSubmissionItem(
            Long courseId,
            Long assignmentId,
            Long submissionId,
            String courseCode,
            String assignmentTitle,
            String studentName,
            SubmissionStatus status,
            Instant submittedAt
    ) {
    }

    public record AdminCheckItem(
            String title,
            String detail,
            String href
    ) {
    }

    public record StudentDashboard(
            Student profile,
            double ipk,
            String predicate,
            int passedCredits,
            int activeCredits,
            int gpaRingPercent,
            List<TodayScheduleItem> todaySchedules,
            List<UpcomingAssignmentItem> upcomingAssignments,
            List<RecentMaterialItem> recentMaterials,
            Map<Integer, Double> ipPerSemester
    ) {
    }

    public record LecturerDashboard(
            Lecturer profile,
            long courseCount,
            long totalParticipants,
            long pendingApprovalCount,
            long activeAssignmentCount,
            List<PendingCheckItem> needsCheckItems,
            List<TodayScheduleItem> todaySchedules,
            Map<String, Integer> gradeDistribution,
            List<RecentSubmissionItem> recentSubmissions
    ) {
    }

    public record AdminDashboard(
            long studentCount,
            long lecturerCount,
            long courseCount,
            long scheduleCount,
            long activeUserCount,
            List<AdminCheckItem> needsCheckItems,
            Map<String, Integer> gradeDistribution,
            List<AuditLog> recentAudits
    ) {
    }
}
