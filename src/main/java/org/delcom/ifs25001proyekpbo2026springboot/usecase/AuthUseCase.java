package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StudyProgram;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.PasswordHasher;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.TransactionRunner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class AuthUseCase {
    public record StudentRegistration(
            String username,
            String nim,
            String displayName,
            String email,
            String prodiText,
            String entryYearText
    ) {
    }

    private record SeedStudentSpec(
            String username,
            String nim,
            String email,
            String displayName,
            StudyProgram prodi,
            int entryYear
    ) {
    }

    private static final String ENTITY_SESSION = "Session";
    private static final String UNKNOWN_ACTOR = "tidak-diketahui";
    private static final String ACTION_SYSTEM_SEED = "SYSTEM_SEED";
    private static final String ACTOR_SYSTEM = "system";

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final LecturerRepository lecturerRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordHasher passwordHasher;
    private final TransactionRunner transactionRunner;

    public AuthUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            AuditLogRepository auditLogRepository,
            PasswordHasher passwordHasher,
            TransactionRunner transactionRunner
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.studentRepository = Objects.requireNonNull(studentRepository);
        this.lecturerRepository = Objects.requireNonNull(lecturerRepository);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.transactionRunner = Objects.requireNonNull(transactionRunner);
    }

    public Student registerStudent(StudentRegistration form, String password, String confirmPassword) {
        if (!Objects.equals(password, confirmPassword)) {
            throw new DomainValidationException("Konfirmasi kata sandi tidak cocok.");
        }
        User.validateRawPassword(password);

        StudyProgram prodi = StudyProgram.fromText(form.prodiText())
                .orElseThrow(() -> new DomainValidationException("Program studi tidak valid."));
        String normalizedUsername = User.normalizeUsername(form.username());
        prodi.validateUsername(normalizedUsername);

        int entryYear;
        try {
            entryYear = Integer.parseInt(form.entryYearText() == null ? "" : form.entryYearText().trim());
        } catch (NumberFormatException ex) {
            throw new DomainValidationException("Angkatan harus berupa angka tahun.");
        }

        String normalizedEmail = User.normalizeEmail(form.email());
        String normalizedName = User.normalizeDisplayName(form.displayName());
        Student candidateStudent = new Student(null, form.nim(), prodi, entryYear, null);

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateUsernameException(normalizedUsername);
        }
        if (normalizedEmail != null && userRepository.existsByEmail(normalizedEmail)) {
            throw new DomainValidationException("Email tersebut sudah terdaftar pada akun lain.");
        }
        if (studentRepository.existsByNim(candidateStudent.nim())) {
            throw new DomainValidationException("NIM '" + candidateStudent.nim() + "' sudah terdaftar.");
        }

        return transactionRunner.inTransaction(() -> {
            User savedUser = userRepository.save(new User(
                    null,
                    normalizedUsername,
                    normalizedEmail,
                    normalizedName,
                    passwordHasher.hash(password),
                    Role.MAHASISWA,
                    true,
                    false,
                    null,
                    null,
                    null,
                    Instant.now()
            ));
            Student savedStudent = studentRepository.save(new Student(
                    savedUser.id(),
                    candidateStudent.nim(),
                    prodi,
                    entryYear,
                    null
            ));
            auditLogRepository.append(AuditLog.of(
                    "USER_REGISTER",
                    savedUser.username(),
                    Role.MAHASISWA.name(),
                    "Student",
                    candidateStudent.nim(),
                    "Registrasi mandiri mahasiswa " + prodi.label()
            ));
            return savedStudent;
        });
    }

    public Lecturer registerLecturer(
            String nidn,
            String displayName,
            String email,
            String expertise,
            String password,
            String confirmPassword
    ) {
        if (!Objects.equals(password, confirmPassword)) {
            throw new DomainValidationException("Konfirmasi kata sandi tidak cocok.");
        }
        User.validateRawPassword(password);

        Lecturer candidateLecturer = new Lecturer(null, nidn, expertise);
        String normalizedUsername = User.normalizeUsername(candidateLecturer.nidn());
        String normalizedEmail = User.normalizeEmail(email);
        String normalizedName = User.normalizeDisplayName(displayName);

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateUsernameException(normalizedUsername);
        }
        if (normalizedEmail != null && userRepository.existsByEmail(normalizedEmail)) {
            throw new DomainValidationException("Email tersebut sudah terdaftar pada akun lain.");
        }
        if (lecturerRepository.existsByNidn(candidateLecturer.nidn())) {
            throw new DomainValidationException("NIDN '" + candidateLecturer.nidn() + "' sudah terdaftar.");
        }

        return transactionRunner.inTransaction(() -> {
            User savedUser = userRepository.save(new User(
                    null,
                    normalizedUsername,
                    normalizedEmail,
                    normalizedName,
                    passwordHasher.hash(password),
                    Role.DOSEN,
                    true,
                    false,
                    null,
                    null,
                    null,
                    Instant.now()
            ));
            Lecturer savedLecturer = lecturerRepository.save(new Lecturer(
                    savedUser.id(),
                    candidateLecturer.nidn(),
                    candidateLecturer.expertise()
            ));
            auditLogRepository.append(AuditLog.of(
                    "USER_REGISTER",
                    savedUser.username(),
                    Role.DOSEN.name(),
                    "Lecturer",
                    candidateLecturer.nidn(),
                    "Registrasi mandiri dosen"
            ));
            return savedLecturer;
        });
    }

    public void changePassword(
            Long userId,
            String actorUsername,
            Role actorRole,
            String currentPassword,
            String newPassword
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new DomainValidationException("Akun tidak ditemukan."));
        if (currentPassword == null || !passwordHasher.matches(currentPassword, user.passwordHash())) {
            throw new DomainValidationException("Kata sandi saat ini tidak cocok.");
        }
        User.validateRawPassword(newPassword);
        userRepository.updatePasswordHash(userId, passwordHasher.hash(newPassword), false);
        auditLogRepository.append(AuditLog.of(
                "PASSWORD_CHANGE",
                actorUsername,
                actorRole.name(),
                "User",
                String.valueOf(userId),
                "Pembaruan kata sandi akun"
        ));
    }

    public void seedDefaultUsers(String rootUsername, String rootPassword, boolean demoEnabled, String demoAccessCode) {
        seedDefaultUsers(rootUsername, rootPassword, "Administrator", demoEnabled, demoAccessCode);
    }

    public void seedDefaultUsers(
            String rootUsername,
            String rootPassword,
            String rootName,
            boolean demoEnabled,
            String demoAccessCode
    ) {
        String normalizedRoot = User.normalizeUsername(rootUsername);
        String safeRootName = (rootName == null || rootName.isBlank()) ? "Administrator" : rootName.trim();
        if (rootPassword != null && !rootPassword.isBlank() && !userRepository.existsByUsername(normalizedRoot)) {
            String rootEmail = userRepository.existsByEmail("admin@sati.local") ? null : "admin@sati.local";
            User root = userRepository.save(new User(
                    null,
                    normalizedRoot,
                    rootEmail,
                    safeRootName,
                    passwordHasher.hash(rootPassword),
                    Role.ADMIN,
                    true,
                    false,
                    null,
                    null,
                    null,
                    Instant.now()
            ));
            auditLogRepository.append(AuditLog.of(
                    ACTION_SYSTEM_SEED,
                    ACTOR_SYSTEM,
                    Role.ADMIN.name(),
                    "User",
                    String.valueOf(root.id()),
                    "Inisialisasi akun admin utama"
            ));
        }

        if (!demoEnabled) {
            return;
        }

        String code = (demoAccessCode == null || demoAccessCode.isBlank())
                ? UUID.randomUUID().toString()
                : demoAccessCode.trim();

        Long lecturerUserId = seedDemoLecturer("0401018801", "jaya@kampus.ac.id", "JAYA SANTOSO",
                "Pemrograman & RPL", "0401018801@" + code);
        seedDemoStudent(
                new SeedStudentSpec("ifs25001", "11S25001", "nicolas@mail.ac.id", "NICOLAS AMBARITA",
                        StudyProgram.INFORMATIKA, 2025),
                lecturerUserId,
                "ifs25001@" + code
        );
    }

    private Long seedDemoLecturer(String nidn, String email, String displayName, String expertise, String rawPassword) {
        var existing = userRepository.findByUsername(nidn);
        if (existing.isPresent()) {
            return existing.get().id();
        }
        String safeEmail = userRepository.existsByEmail(email) ? null : email;
        return transactionRunner.inTransaction(() -> {
            User saved = userRepository.save(new User(
                    null, nidn, safeEmail, displayName, passwordHasher.hash(rawPassword),
                    Role.DOSEN, true, false, null, null, null, Instant.now()
            ));
            lecturerRepository.save(new Lecturer(saved.id(), nidn, expertise));
            auditLogRepository.append(AuditLog.of(
                    ACTION_SYSTEM_SEED, ACTOR_SYSTEM, Role.ADMIN.name(), "Lecturer", nidn,
                    "Inisialisasi akun demo dosen"
            ));
            return saved.id();
        });
    }

    private void seedDemoStudent(SeedStudentSpec spec, Long advisorUserId, String rawPassword) {
        if (userRepository.existsByUsername(spec.username()) || studentRepository.existsByNim(spec.nim())) {
            return;
        }
        String safeEmail = userRepository.existsByEmail(spec.email()) ? null : spec.email();
        transactionRunner.inTransaction(() -> {
            User saved = userRepository.save(new User(
                    null, spec.username(), safeEmail, spec.displayName(), passwordHasher.hash(rawPassword),
                    Role.MAHASISWA, true, false, null, null, null, Instant.now()
            ));
            studentRepository.save(new Student(saved.id(), spec.nim(), spec.prodi(), spec.entryYear(), advisorUserId));
            auditLogRepository.append(AuditLog.of(
                    ACTION_SYSTEM_SEED, ACTOR_SYSTEM, Role.ADMIN.name(), "Student", spec.nim(),
                    "Inisialisasi akun demo mahasiswa"
            ));
        });
    }

    public void recordLoginSuccess(String username, Role role, String clientIp) {
        auditLogRepository.append(AuditLog.of(
                "AUTH_LOGIN_SUCCESS",
                username,
                role.name(),
                ENTITY_SESSION,
                username,
                "Masuk ke sistem dari IP " + safeIp(clientIp)
        ));
    }

    public void recordLoginFailure(String identifier, String clientIp) {
        String safeName = (identifier == null || identifier.isBlank()) ? UNKNOWN_ACTOR : identifier.trim();
        auditLogRepository.append(AuditLog.of(
                "AUTH_LOGIN_FAILURE",
                safeName,
                "ANONYMOUS",
                ENTITY_SESSION,
                safeName,
                "Percobaan masuk gagal dari IP " + safeIp(clientIp)
        ));
    }

    public void recordLoginLocked(String identifier, String clientIp) {
        String safeName = (identifier == null || identifier.isBlank()) ? UNKNOWN_ACTOR : identifier.trim();
        auditLogRepository.append(AuditLog.of(
                "AUTH_LOGIN_LOCKED",
                safeName,
                "ANONYMOUS",
                ENTITY_SESSION,
                safeName,
                "Login dikunci sementara dari IP " + safeIp(clientIp)
        ));
    }

    public void recordLogout(String username, Role role) {
        auditLogRepository.append(AuditLog.of(
                "AUTH_LOGOUT",
                username,
                role.name(),
                ENTITY_SESSION,
                username,
                "Keluar dari sistem"
        ));
    }

    private String safeIp(String ip) {
        return (ip == null || ip.isBlank()) ? "lokal" : ip.trim();
    }
}
