package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.SubmissionStatus;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class JdbcRepositoriesCoverageTest {

    @Autowired private UserRepository users;
    @Autowired private StudentRepository students;
    @Autowired private LecturerRepository lecturers;
    @Autowired private CourseRepository courses;
    @Autowired private EnrollmentRepository enrollments;
    @Autowired private AssignmentRepository assignments;
    @Autowired private SubmissionRepository submissions;

    private User newUser(String username, String email, Role role) {
        return users.save(new User(null, username, email, "Nama " + username, "hash", role,
                true, false, null, null, null, Instant.now()));
    }

    @Test
    void userStudentAndLecturerRepositoriesCoverLookupsAndUpdates() {
        User lecUser = newUser("covlec01", "covlec01@del.ac.id", Role.DOSEN);
        lecturers.save(new Lecturer(lecUser.id(), "9990001111", "Jaringan"));
        lecturers.update(new Lecturer(lecUser.id(), "9990001112", "Keamanan"));
        assertThat(lecturers.findByNidn("9990001112")).isPresent();
        assertThat(lecturers.existsByNidn("9990001112")).isTrue();
        assertThat(lecturers.existsByNidn("0000000000")).isFalse();
        assertThat(lecturers.findAllOrderByNidn()).extracting(Lecturer::nidn).contains("9990001112");

        User stuUser = newUser("ifs25777", "ifs25777@del.ac.id", Role.MAHASISWA);
        Student saved = students.save(new Student(stuUser.id(), "11S25777", StudyProgram.INFORMATIKA, 2025, null));
        students.update(new Student(saved.userId(), "11S25778", StudyProgram.INFORMATIKA, 2024, null));
        students.setAdvisor(stuUser.id(), lecUser.id());
        assertThat(students.findByNim("11S25778")).get().extracting(Student::advisorUserId).isEqualTo(lecUser.id());
        assertThat(students.existsByNim("11S25778")).isTrue();
        assertThat(students.existsByNim("11S00000")).isFalse();
        assertThat(students.findByUserId(stuUser.id())).isPresent();
        assertThat(students.findAllOrderByNim()).extracting(Student::nim).contains("11S25778");

        assertThat(users.findByUsernameOrEmail("ifs25777@del.ac.id")).isPresent();
        assertThat(users.existsByEmail("ifs25777@del.ac.id")).isTrue();
        assertThat(users.existsByEmail(null)).isFalse();
        long activeBefore = users.countActive();
        users.updateActive(stuUser.id(), false);
        assertThat(users.countActive()).isEqualTo(activeBefore - 1);
        users.updatePasswordHash(stuUser.id(), "hash-baru", true);
        assertThat(users.findById(stuUser.id())).get().extracting(User::mustChangePassword).isEqualTo(true);
        users.update(users.findById(stuUser.id()).orElseThrow().withProfile("Nama Baru", "baru@del.ac.id", "0812", "Alamat"));
        assertThat(users.findById(stuUser.id())).get().extracting(User::phone).isEqualTo("0812");
        assertThat(users.findAllOrderByCreatedAtDesc()).isNotEmpty();
        users.deleteById(stuUser.id());
        assertThat(users.findById(stuUser.id())).isEmpty();
    }

    @Test
    void courseAndEnrollmentRepositoriesCoverUpdatesCountsAndDeletes() {
        User lecUser = newUser("covlec02", "covlec02@del.ac.id", Role.DOSEN);
        lecturers.save(new Lecturer(lecUser.id(), "9990002222", "Basis Data"));
        User stuUser = newUser("ifs25888", "ifs25888@del.ac.id", Role.MAHASISWA);
        students.save(new Student(stuUser.id(), "11S25888", StudyProgram.INFORMATIKA, 2025, null));

        Course course = courses.save(new Course(null, "ZZ901", "Mata Kuliah Uji", 3, 2, lecUser.id()));
        Course renamed = courses.update(new Course(course.id(), "ZZ902", "Mata Kuliah Uji 2", 4, 3, lecUser.id()));
        assertThat(courses.findByCode("ZZ902")).get().extracting(Course::credits).isEqualTo(4);
        assertThat(courses.existsByCode("ZZ902")).isTrue();
        assertThat(courses.existsByCode("ZZ000")).isFalse();
        assertThat(courses.findByLecturer(lecUser.id())).hasSize(1);
        assertThat(courses.countByLecturer(lecUser.id())).isEqualTo(1L);
        assertThat(courses.findById(renamed.id())).isPresent();

        enrollments.save(Enrollment.taken(stuUser.id(), course.id()));
        Enrollment graded = enrollments.find(stuUser.id(), course.id()).orElseThrow()
                .withScores(80, 70, 90, "covlec02");
        enrollments.update(graded);
        assertThat(enrollments.find(stuUser.id(), course.id())).get().extracting(Enrollment::graded).isEqualTo(true);
        assertThat(enrollments.findByStudent(stuUser.id())).hasSize(1);
        assertThat(enrollments.findByCourse(course.id())).hasSize(1);
        assertThat(enrollments.findAll()).isNotEmpty();
        assertThat(enrollments.countByCourseIds()).containsEntry(course.id(), 1L);
        enrollments.delete(stuUser.id(), course.id());
        assertThat(enrollments.find(stuUser.id(), course.id())).isEmpty();

        courses.deleteById(course.id());
        assertThat(courses.findById(course.id())).isEmpty();
    }

    @Test
    void submissionRepositoryCoversFailureApprovalCountsAndQueries() {
        User lecUser = newUser("covlec03", "covlec03@del.ac.id", Role.DOSEN);
        lecturers.save(new Lecturer(lecUser.id(), "9990003333", "RPL"));
        User stuUser = newUser("ifs25999", "ifs25999@del.ac.id", Role.MAHASISWA);
        students.save(new Student(stuUser.id(), "11S25999", StudyProgram.INFORMATIKA, 2025, null));
        Course course = courses.save(new Course(null, "ZZ903", "MK Submission", 3, 1, lecUser.id()));
        enrollments.save(Enrollment.taken(stuUser.id(), course.id()));
        Assignment asg = assignments.save(new Assignment(
                null, course.id(), "Tugas Cov", "Desk", LocalDate.now().plusDays(2), null, null, null, Instant.now()));

        Submission sub = submissions.upsertNewAttempt(asg.id(), stuUser.id(),
                new StoredFile("a.txt", "sub/a.txt"), SubmissionStatus.SEDANG);
        assertThat(submissions.findByAssignmentAndStudent(asg.id(), stuUser.id())).isPresent();
        assertThat(submissions.findByAssignment(asg.id())).hasSize(1);
        assertThat(submissions.findByStudentAndCourse(stuUser.id(), course.id())).hasSize(1);
        assertThat(submissions.findRecentForLecturer(lecUser.id(), 5)).hasSize(1);

        assertThat(submissions.markAiFailed(sub.id(), 1, null)).isTrue();
        assertThat(submissions.findById(sub.id())).get().extracting(Submission::status).isEqualTo(SubmissionStatus.GAGAL);
        assertThat(submissions.countByStatusAll(SubmissionStatus.GAGAL)).isGreaterThanOrEqualTo(1L);
        assertThat(submissions.countByStatusForLecturer(SubmissionStatus.GAGAL, lecUser.id())).isEqualTo(1L);

        submissions.markGrading(sub.id());
        assertThat(submissions.markAiFailed(sub.id(), 1, "x".repeat(600))).isTrue();
        submissions.markGrading(sub.id());
        assertThat(submissions.markAiResult(sub.id(), 1, new AiGradeResult(70, "sedang", "-", "ok"))).isTrue();
        assertThat(submissions.countByStatusForLecturer(SubmissionStatus.DRAFT_AI, lecUser.id())).isEqualTo(1L);

        submissions.approve(sub.id(), 88.5, "Bagus", "covlec03");
        assertThat(submissions.findById(sub.id())).get()
                .extracting(Submission::finalScore).isEqualTo(88.5);
    }
}
