package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository {
    Optional<Submission> findByAssignmentAndStudent(Long assignmentId, Long studentUserId);

    Optional<Submission> findById(Long id);

    List<Submission> findByAssignment(Long assignmentId);

    List<Submission> findByStudentAndCourse(Long studentUserId, Long courseId);

    List<Submission> findRecentForLecturer(Long lecturerUserId, int limit);

    Submission upsertNewAttempt(Long assignmentId, Long studentUserId, StoredFile file, SubmissionStatus initialStatus);

    boolean markAiResult(Long id, int attempt, AiGradeResult result);

    boolean markAiFailed(Long id, int attempt, String note);

    void markGrading(Long id);

    void approve(Long id, double score, String feedback, String approvedBy);

    long countByStatusForLecturer(SubmissionStatus status, Long lecturerUserId);

    long countByStatusAll(SubmissionStatus status);
}
