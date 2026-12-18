package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.UploadedFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthAndUserAdminUseCaseTest {
    private InMemoryRepos repos;
    private AuthUseCase authUseCase;
    private UserAdminUseCase userAdminUseCase;
    private ProfileUseCase profileUseCase;

    @BeforeEach
    void setUp() {
        repos = new InMemoryRepos();
        authUseCase = new AuthUseCase(repos.users, repos.students, repos.lecturers, repos.audit, repos.hasher, repos.tx);
        userAdminUseCase = new UserAdminUseCase(repos.users, repos.audit, repos.hasher, repos.tokenCleaner);
        profileUseCase = new ProfileUseCase(repos.users, repos.students, repos.lecturers, repos.storage);
    }

    @Test
    void registerStudentAndLecturerValidatesPrefixesDuplicatesAndPassword() {
        Student st = authUseCase.registerStudent(
                new AuthUseCase.StudentRegistration("ifs25009", "11S25009", "Budi", "budi@del.ac.id", "Informatika", "2025"),
                "rahasia-sati-1", "rahasia-sati-1"
        );
        assertThat(st.nim()).isEqualTo("11S25009");
        assertThat(st.studyProgram()).isEqualTo(StudyProgram.INFORMATIKA);
        assertThat(repos.users.findByUsername("ifs25009")).get().extracting(User::role).isEqualTo(Role.MAHASISWA);

        assertThatThrownBy(() -> authUseCase.registerStudent(
                new AuthUseCase.StudentRegistration("xyz25010", "11S25010", "Ani", null, "Informatika", "2025"),
                "rahasia-sati-1", "rahasia-sati-1"
        )).isInstanceOf(DomainValidationException.class);

        assertThatThrownBy(() -> authUseCase.registerStudent(
                new AuthUseCase.StudentRegistration("IFS25009", "11S25011", "Duplikat", null, "Informatika", "2025"),
                "rahasia-sati-1", "rahasia-sati-1"
        )).isInstanceOf(DuplicateUsernameException.class);

        assertThatThrownBy(() -> authUseCase.registerStudent(
                new AuthUseCase.StudentRegistration("ifs25012", "11S25012", "Sandipendek", null, "Informatika", "2025"),
                "pendek", "pendek"
        )).isInstanceOf(DomainValidationException.class);

        Lecturer lec = authUseCase.registerLecturer(
                "0402029001", "Dr. Sari", "sari@del.ac.id", "Basis Data",
                "rahasia-dosen-1", "rahasia-dosen-1"
        );
        assertThat(lec.nidn()).isEqualTo("0402029001");
        assertThat(repos.users.findByUsername("0402029001")).get().extracting(User::role).isEqualTo(Role.DOSEN);
    }

    @Test
    void seedDefaultUsersRespectsDemoEnabledFlag() {
        authUseCase.seedDefaultUsers("admin", "admin", false, "1234");
        assertThat(repos.users.findByUsername("admin")).isPresent();
        assertThat(repos.users.findByUsername("ifs25001")).isEmpty();

        authUseCase.seedDefaultUsers("admin", "admin", true, "1234");
        assertThat(repos.users.findByUsername("ifs25001")).isPresent();
        assertThat(repos.users.findByUsername("0401018801")).isPresent();
        User demoStudent = repos.users.findByUsername("ifs25001").orElseThrow();
        assertThat(repos.hasher.matches("ifs25001@1234", demoStudent.passwordHash())).isTrue();
    }

    @Test
    void userAdminCreatesRandomTempPasswordPreventsSelfDisableAndResetsPassword() {
        authUseCase.seedDefaultUsers("admin", "admin", false, "1234");
        User admin = repos.users.findByUsername("admin").orElseThrow();

        UserAdminUseCase.CreatedUser created = userAdminUseCase.createUser(admin, "dosenbaru", "d@del.ac.id", "Dosen Baru", Role.DOSEN);
        assertThat(created.temporaryPassword()).hasSize(12);
        assertThat(created.user().mustChangePassword()).isTrue();
        assertThat(repos.hasher.matches(created.temporaryPassword(), created.user().passwordHash())).isTrue();

        assertThatThrownBy(() -> userAdminUseCase.toggleUserActive(admin, admin.id()))
                .isInstanceOf(DomainValidationException.class);

        User toggled = userAdminUseCase.toggleUserActive(admin, created.user().id());
        assertThat(toggled.active()).isFalse();

        String resetPw = userAdminUseCase.resetPassword(admin, created.user().id());
        assertThat(resetPw).hasSize(12);
        assertThat(repos.cleanedRememberMeUsers).contains("dosenbaru");
        assertThat(repos.users.findById(created.user().id())).get().extracting(User::mustChangePassword).isEqualTo(true);

        authUseCase.changePassword(created.user().id(), "dosenbaru", Role.DOSEN, resetPw, "sandi-baru-aman");
        assertThat(repos.users.findById(created.user().id())).get().extracting(User::mustChangePassword).isEqualTo(false);

        User nonAdmin = created.user();
        assertThatThrownBy(() -> userAdminUseCase.listUsers(nonAdmin.role()))
                .isInstanceOf(ForbiddenActionException.class);
        assertThat(userAdminUseCase.searchAudit(admin, new UserAdminUseCase.AuditFilter(null, null, null, null), 1).items())
                .isNotEmpty();
    }

    @Test
    void profileSavesInfoAndAutoAssignsPersistentAdvisor() {
        authUseCase.registerLecturer("0401018801", "Dosen Satu", null, "RPL", "sandi-dosen-1", "sandi-dosen-1");
        authUseCase.registerLecturer("0401018802", "Dosen Dua", null, "AI", "sandi-dosen-2", "sandi-dosen-2");
        Student st = authUseCase.registerStudent(
                new AuthUseCase.StudentRegistration("ifs25001", "11S25001", "Nicolas", null, "Informatika", "2025"),
                "sandi-mhs-1", "sandi-mhs-1");

        ProfileUseCase.ProfileDetails details = profileUseCase.loadProfile(st.userId());
        assertThat(details.advisorUser()).isNotNull();
        Optional<Lecturer> advisor = profileUseCase.advisorOf(repos.students.findByUserId(st.userId()).orElseThrow());
        assertThat(advisor).isPresent();

        User updated = profileUseCase.saveProfile(st.userId(), "Nicolas Updated", "nico@del.ac.id", "08123", "Laguboti");
        assertThat(updated.displayName()).isEqualTo("Nicolas Updated");
        assertThat(updated.email()).isEqualTo("nico@del.ac.id");

        byte[] fakeImg = "png-bytes".getBytes(StandardCharsets.UTF_8);
        User withPhoto = profileUseCase.savePhoto(st.userId(),
                new UploadedFile("avatar.png", fakeImg.length, () -> new ByteArrayInputStream(fakeImg)));
        assertThat(withPhoto.photoKey()).isNotBlank();
        assertThat(profileUseCase.resolvePhotoForUsername("ifs25001")).isPresent();

        User fallbackAuditUser = new User(99L, "tamu", null, "Tamu", "x", Role.MAHASISWA, true, false, null, null, null, Instant.now());
        assertThat(userAdminUseCase.listRecentAudit(fallbackAuditUser, 10)).isEmpty();
    }
}
