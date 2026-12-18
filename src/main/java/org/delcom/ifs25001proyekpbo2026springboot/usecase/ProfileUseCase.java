package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.UploadedFile;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.FileStorage;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ProfileUseCase {
    public static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;
    private static final String MSG_USER_NOT_FOUND = "Pengguna tidak ditemukan.";

    public record ProfileDetails(
            User user,
            Student student,
            Lecturer lecturer,
            User advisorUser,
            Lecturer advisorLecturer
    ) {
    }

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final LecturerRepository lecturerRepository;
    private final FileStorage fileStorage;

    public ProfileUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            FileStorage fileStorage
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.studentRepository = Objects.requireNonNull(studentRepository);
        this.lecturerRepository = Objects.requireNonNull(lecturerRepository);
        this.fileStorage = Objects.requireNonNull(fileStorage);
    }

    public ProfileDetails loadProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(MSG_USER_NOT_FOUND));
        Student student = user.role() == Role.MAHASISWA
                ? studentRepository.findByUserId(userId).orElse(null)
                : null;
        Lecturer lecturer = user.role() == Role.DOSEN
                ? lecturerRepository.findByUserId(userId).orElse(null)
                : null;

        User advisorUser = null;
        Lecturer advisorLecturer = null;
        if (student != null) {
            Optional<Lecturer> advisor = advisorOf(student);
            if (advisor.isPresent()) {
                advisorLecturer = advisor.get();
                advisorUser = userRepository.findById(advisorLecturer.userId()).orElse(null);
            }
        }
        return new ProfileDetails(user, student, lecturer, advisorUser, advisorLecturer);
    }

    public User saveProfile(Long userId, String displayName, String email, String phone, String address) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Pengguna tidak ditemukan."));
        String normalizedEmail = User.normalizeEmail(email);
        if (normalizedEmail != null && !normalizedEmail.equals(existing.email())
                && userRepository.existsByEmail(normalizedEmail)) {
            throw new DomainValidationException("Email tersebut sudah digunakan oleh akun lain.");
        }
        User updated = existing.withProfile(displayName, normalizedEmail, phone, address);
        return userRepository.update(updated);
    }

    public User savePhoto(Long userId, UploadedFile file) {
        if (file == null || file.size() <= 0) {
            throw new DomainValidationException("Pilih berkas gambar foto profil terlebih dahulu.");
        }
        if (file.size() > MAX_PHOTO_BYTES) {
            throw new DomainValidationException("Ukuran foto profil maksimal 5 MB.");
        }
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Pengguna tidak ditemukan."));
        String previousKey = existing.photoKey();
        String newKey;
        try (InputStream in = file.content().get()) {
            newKey = fileStorage.savePhoto(userId, in);
        } catch (DomainValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainValidationException("Gagal membaca berkas foto profil.");
        }
        User updated = userRepository.update(existing.withPhotoKey(newKey));
        if (previousKey != null && !previousKey.equals(newKey)) {
            fileStorage.delete(previousKey);
        }
        return updated;
    }

    public Optional<Path> resolvePhotoForUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByUsername(User.normalizeUsername(username))
                .map(User::photoKey)
                .filter(k -> k != null && !k.isBlank())
                .map(fileStorage::resolve);
    }

    /**
     * Dosen wali mahasiswa. Bila belum ditetapkan, dipilih otomatis per angkatan dari daftar dosen
     * (urut NIDN) lalu disimpan agar konsisten.
     */
    public Optional<Lecturer> advisorOf(Student student) {
        List<Lecturer> allLecturers = lecturerRepository.findAllOrderByNidn();
        if (student.advisorUserId() != null) {
            Optional<Lecturer> existing = allLecturers.stream()
                    .filter(l -> l.userId().equals(student.advisorUserId()))
                    .findFirst();
            if (existing.isPresent()) {
                return existing;
            }
        }
        if (allLecturers.isEmpty()) {
            return Optional.empty();
        }
        Lecturer chosen = allLecturers.get(Math.floorMod(student.entryYear() - 2022, allLecturers.size()));
        studentRepository.setAdvisor(student.userId(), chosen.userId());
        return Optional.of(chosen);
    }
}
