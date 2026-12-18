package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Course;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Enrollment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Schedule;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MasterDataAndEnrollmentUseCaseTest {
    private InMemoryRepos repos;
    private AuthUseCase authUseCase;
    private MasterDataUseCase masterDataUseCase;
    private EnrollmentUseCase enrollmentUseCase;
    private User admin;

    @BeforeEach
    void setUp() {
        repos = new InMemoryRepos();
        authUseCase = new AuthUseCase(repos.users, repos.students, repos.lecturers, repos.audit, repos.hasher, repos.tx);
        masterDataUseCase = new MasterDataUseCase(
                new MasterDataUseCase.MasterStores(
                        repos.users, repos.students, repos.lecturers, repos.courses, repos.schedules
                ),
                new MasterDataUseCase.MasterServices(
                        repos.enrollments, repos.audit, repos.hasher, repos.tx
                )
        );
        enrollmentUseCase = new EnrollmentUseCase(
                repos.enrollments, repos.courses, repos.schedules, repos.users, repos.audit, repos.tx
        );
        authUseCase.seedDefaultUsers("admin", "admin", false, "1234");
        admin = repos.users.findByUsername("admin").orElseThrow();
    }

    @Test
    void masterDataCrudEnforcesAdminRoleLecturerDeleteBlockAndScheduleConflicts() {
        UserAdminUseCase.CreatedUser lec1 = masterDataUseCase.createLecturer(
                admin, new MasterDataUseCase.LecturerForm("0401018801", "Jaya Santoso", "jaya@del.ac.id", "RPL")
        );
        UserAdminUseCase.CreatedUser lec2 = masterDataUseCase.createLecturer(
                admin, new MasterDataUseCase.LecturerForm("0401018802", "Siti Rahma", "siti@del.ac.id", "AI")
        );
        UserAdminUseCase.CreatedUser mhs = masterDataUseCase.createStudent(
                admin, new MasterDataUseCase.StudentForm("ifs25001", "11S25001", "Nicolas", "nico@del.ac.id", "Informatika", 2025)
        );
        assertThat(mhs.temporaryPassword()).hasSize(12);
        assertThat(mhs.user().mustChangePassword()).isTrue();

        assertThatThrownBy(() -> masterDataUseCase.listStudents(mhs.user(), ""))
                .isInstanceOf(ForbiddenActionException.class);

        Course c1 = masterDataUseCase.createCourse(admin, new MasterDataUseCase.CourseForm("if101", "Alpro", 3, 1, lec1.user().id()));
        Course c2 = masterDataUseCase.createCourse(admin, new MasterDataUseCase.CourseForm("IF102", "PBO", 3, 2, lec2.user().id()));
        assertThat(c1.code()).isEqualTo("IF101");

        assertThatThrownBy(() -> masterDataUseCase.deleteLecturer(admin, lec1.user().id()))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("mengampu");

        Schedule s1 = masterDataUseCase.saveSchedule(admin, null, c1.id(), 1, LocalTime.of(8, 0), LocalTime.of(10, 0), "R.101");
        assertThatThrownBy(() -> masterDataUseCase.saveSchedule(admin, null, c2.id(), 1, LocalTime.of(9, 0), LocalTime.of(11, 0), "R.101"))
                .isInstanceOf(DomainValidationException.class);

        Schedule updated = masterDataUseCase.saveSchedule(admin, s1.id(), c1.id(), 1, LocalTime.of(8, 0), LocalTime.of(10, 30), "R.101");
        assertThat(updated.endTime()).isEqualTo(LocalTime.of(10, 30));

        assertThat(masterDataUseCase.scheduleFor(admin)).hasSize(1);
        assertThat(masterDataUseCase.scheduleFor(lec1.user())).hasSize(1);
        assertThat(masterDataUseCase.scheduleFor(lec2.user())).isEmpty();
        assertThat(masterDataUseCase.scheduleFor(mhs.user())).isEmpty();

        masterDataUseCase.updateStudent(admin, mhs.user().id(),
                new MasterDataUseCase.StudentForm("ifs25001", "11S25001", "Nicolas Baru", "nico2@del.ac.id", "Informatika", 2025));
        masterDataUseCase.updateLecturer(admin, lec2.user().id(),
                new MasterDataUseCase.LecturerForm("0401018802", "Siti Rahma Ph.D", "siti2@del.ac.id", "ML"));
        masterDataUseCase.updateCourse(admin, c2.id(),
                new MasterDataUseCase.CourseForm("IF102", "PBO Lanjut", 4, 2, lec2.user().id()));
        assertThat(masterDataUseCase.listStudents(admin, "nicolas")).hasSize(1);
        assertThat(masterDataUseCase.listLecturers(admin, "siti")).hasSize(1);
        assertThat(masterDataUseCase.listCourses(admin, "lanjut")).hasSize(1);
        masterDataUseCase.deleteStudent(admin, mhs.user().id());
        assertThat(repos.students.findByUserId(mhs.user().id())).isEmpty();

        masterDataUseCase.deleteSchedule(admin, updated.id());
        masterDataUseCase.deleteCourse(admin, c1.id());
        masterDataUseCase.deleteLecturer(admin, lec1.user().id());
        assertThat(repos.lecturers.findByUserId(lec1.user().id())).isEmpty();
    }

    @Test
    void krsEnforcesDuplicate24CreditLimitAndBlocksDropOnGradedCourse() {
        UserAdminUseCase.CreatedUser lec = masterDataUseCase.createLecturer(
                admin, new MasterDataUseCase.LecturerForm("0401018801", "Jaya", null, "RPL")
        );
        UserAdminUseCase.CreatedUser mhs = masterDataUseCase.createStudent(
                admin, new MasterDataUseCase.StudentForm("ifs25001", "11S25001", "Nicolas", null, "Informatika", 2025)
        );

        List<Course> courses = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            courses.add(masterDataUseCase.createCourse(
                    admin, new MasterDataUseCase.CourseForm("IF10" + i, "MK " + i, 3, 1, lec.user().id())
            ));
        }

        for (int i = 0; i < 8; i++) {
            enrollmentUseCase.enroll(mhs.user(), courses.get(i).id());
        }
        assertThat(enrollmentUseCase.catalogFor(mhs.user()).activeCredits()).isEqualTo(24);

        assertThatThrownBy(() -> enrollmentUseCase.enroll(mhs.user(), courses.get(0).id()))
                .isInstanceOf(DomainValidationException.class);

        assertThatThrownBy(() -> enrollmentUseCase.enroll(mhs.user(), courses.get(8).id()))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("24");

        enrollmentUseCase.drop(mhs.user(), courses.get(7).id());
        assertThat(enrollmentUseCase.catalogFor(mhs.user()).activeCredits()).isEqualTo(21);

        Enrollment e0 = repos.enrollments.find(mhs.user().id(), courses.get(0).id()).orElseThrow();
        repos.enrollments.update(e0.withScores(85, 85, 85, "admin"));
        assertThatThrownBy(() -> enrollmentUseCase.drop(mhs.user(), courses.get(0).id()))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dinilai");
    }

    @Test
    void seedSampleDataPopulatesNineCoursesWhenDemoEnabled() {
        authUseCase.seedDefaultUsers("admin", "admin", true, "1234");
        masterDataUseCase.seedSampleDataIfEmpty(true);
        assertThat(repos.courses.findAllOrdered()).hasSize(9);
        assertThat(repos.schedules.findAllOrdered()).hasSize(9);
        masterDataUseCase.seedSampleDataIfEmpty(true);
        assertThat(repos.courses.findAllOrdered()).hasSize(9);
    }
}
