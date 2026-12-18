package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class JdbcRepositoriesTest {

    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private AssignmentRepository assignmentRepository;
    @Autowired private SubmissionRepository submissionRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AiConfigStore aiConfigStore;
    @Autowired private JdbcClient jdbcClient;

    @Test
    void jdbcRepositoriesSupportCrudAtomicSubmissionAttemptAndAuditSearch() {
        User lecturer = userRepository.save(new User(null, "lect_jdbc", "lj@del.ac.id", "Dosen JDBC",
                "hash", Role.DOSEN, true, false, null, null, null, Instant.now()));
        User student = userRepository.save(new User(null, "ifs99001", "sj@del.ac.id", "Mhs JDBC",
                "hash", Role.MAHASISWA, true, false, null, null, null, Instant.now()));

        Course course = courseRepository.save(new Course(null, "IF999", "Pengujian Perangkat Lunak", 3, 5, lecturer.id()));
        enrollmentRepository.save(Enrollment.taken(student.id(), course.id()));
        assertThat(enrollmentRepository.find(student.id(), course.id())).isPresent();

        Assignment asg = assignmentRepository.save(new Assignment(
                null, course.id(), "Tugas JDBC", "Deskripsi", LocalDate.now().plusDays(3), null, null, null, Instant.now()
        ));

        Submission sub1 = submissionRepository.upsertNewAttempt(asg.id(), student.id(),
                new StoredFile("v1.txt", "sub/v1.txt"), SubmissionStatus.SEDANG);
        assertThat(sub1.attempt()).isEqualTo(1);

        Submission sub2 = submissionRepository.upsertNewAttempt(asg.id(), student.id(),
                new StoredFile("v2.txt", "sub/v2.txt"), SubmissionStatus.SEDANG);
        assertThat(sub2.id()).isEqualTo(sub1.id());
        assertThat(sub2.attempt()).isEqualTo(2);

        // Stale attempt 1 must be ignored atomically
        assertThat(submissionRepository.markAiResult(sub2.id(), 1, new AiGradeResult(10, "rendah", "", ""))).isFalse();
        assertThat(submissionRepository.markAiResult(sub2.id(), 2, new AiGradeResult(92.5, "tinggi", "ok", "bagus"))).isTrue();

        Submission latest = submissionRepository.findById(sub2.id()).orElseThrow();
        assertThat(latest.status()).isEqualTo(SubmissionStatus.DRAFT_AI);
        assertThat(latest.aiScore()).isEqualTo(92.5);

        auditLogRepository.append(AuditLog.of("JDBC_TEST", "lect_jdbc", "DOSEN", "Course", "IF999", "Detail"));
        assertThat(auditLogRepository.count("JDBC_TEST", "lect_jdbc", null, null)).isEqualTo(1);
        assertThat(auditLogRepository.search("JDBC_TEST", "lect_jdbc", null, null, 10, 0)).hasSize(1);

        aiConfigStore.save(new AiConfigStore.StoredAiConfig(
                "https://delcom.org/api/v1", "llm_secret_test_value_1234", "deepseek-v4-flash", false
        ));
        String storedRaw = jdbcClient.sql("SELECT setting_value FROM app_settings WHERE setting_key = 'ai.key'")
                .query(String.class)
                .single();
        assertThat(storedRaw).startsWith("v1:").doesNotContain("llm_secret_test_value_1234");
        AiConfigStore.StoredAiConfig loaded = aiConfigStore.load().orElseThrow();
        assertThat(loaded.endpoint()).isEqualTo("https://delcom.org/api/v1");
        assertThat(loaded.apiKey()).isEqualTo("llm_secret_test_value_1234");
        assertThat(loaded.model()).isEqualTo("deepseek-v4-flash");

        aiConfigStore.clear();
        assertThat(aiConfigStore.load()).isEmpty();
    }
}
