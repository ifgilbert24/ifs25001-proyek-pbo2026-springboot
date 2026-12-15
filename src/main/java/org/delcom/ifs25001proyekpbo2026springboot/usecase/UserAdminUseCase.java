package org.delcom.ifs25001proyekpbo2026springboot.usecase;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DuplicateUsernameException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ForbiddenActionException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.ResourceNotFoundException;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AuditLog;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.PasswordHasher;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.RememberMeTokenCleaner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.PasswordGenerator;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public class UserAdminUseCase {
    public static final int AUDIT_PAGE_SIZE = 25;

    public record CreatedUser(User user, String temporaryPassword) {
    }

    public record AuditFilter(String action, String actorUsername, Instant from, Instant to) {
    }

    public record AuditPage(List<AuditLog> items, long totalItems, int page, int totalPages) {
    }

    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordHasher passwordHasher;
    private final RememberMeTokenCleaner rememberMeTokenCleaner;

    public UserAdminUseCase(
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            PasswordHasher passwordHasher,
            RememberMeTokenCleaner rememberMeTokenCleaner
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.auditLogRepository = Objects.requireNonNull(auditLogRepository);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.rememberMeTokenCleaner = Objects.requireNonNull(rememberMeTokenCleaner);
    }

    public List<User> listUsers(Role actorRole) {
        requireAdmin(actorRole);
        return userRepository.findAllOrderByCreatedAtDesc();
    }

    public CreatedUser createUser(
            User actor,
            String username,
            String email,
            String displayName,
            Role targetRole
    ) {
        requireAdmin(actor.role());
        Objects.requireNonNull(targetRole, "Peran pengguna wajib dipilih.");

        String normalizedUsername = User.normalizeUsername(username);
        String normalizedEmail = User.normalizeEmail(email);
        String normalizedDisplayName = User.normalizeDisplayName(displayName);

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateUsernameException(normalizedUsername);
        }
        if (normalizedEmail != null && userRepository.existsByEmail(normalizedEmail)) {
            throw new DomainValidationException("Email tersebut sudah digunakan oleh akun lain.");
        }

        String temporaryPassword = PasswordGenerator.generateTemporary();
        User saved = userRepository.save(new User(
                null,
                normalizedUsername,
                normalizedEmail,
                normalizedDisplayName,
                passwordHasher.hash(temporaryPassword),
                targetRole,
                true,
                true,
                null,
                null,
                null,
                Instant.now()
        ));

        auditLogRepository.append(AuditLog.of(
                "USER_CREATE",
                actor.username(),
                actor.role().name(),
                "User",
                String.valueOf(saved.id()),
                "Membuat akun '" + saved.username() + "' dengan peran " + saved.role().label()
        ));
        return new CreatedUser(saved, temporaryPassword);
    }

    public User toggleUserActive(User actor, Long targetUserId) {
        requireAdmin(actor.role());
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Pengguna tidak ditemukan."));
        if (target.id().equals(actor.id())) {
            throw new DomainValidationException("Akun Anda sendiri tidak dapat dinonaktifkan.");
        }

        boolean nextActive = !target.active();
        userRepository.updateActive(targetUserId, nextActive);
        if (!nextActive) {
            rememberMeTokenCleaner.removeUserTokens(target.username());
        }
        User updated = new User(
                target.id(),
                target.username(),
                target.email(),
                target.displayName(),
                target.passwordHash(),
                target.role(),
                nextActive,
                target.mustChangePassword(),
                target.phone(),
                target.address(),
                target.photoKey(),
                target.createdAt()
        );

        auditLogRepository.append(AuditLog.of(
                "USER_STATUS_CHANGE",
                actor.username(),
                actor.role().name(),
                "User",
                String.valueOf(targetUserId),
                "Mengubah status '" + target.username() + "' menjadi " + (nextActive ? "Aktif" : "Nonaktif")
        ));
        return updated;
    }

    public String resetPassword(User actor, Long targetUserId) {
        requireAdmin(actor.role());
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Pengguna tidak ditemukan."));
        if (target.id().equals(actor.id())) {
            throw new DomainValidationException("Gunakan halaman Profil untuk mengubah kata sandi Anda sendiri.");
        }

        String temporaryPassword = PasswordGenerator.generateTemporary();
        userRepository.updatePasswordHash(targetUserId, passwordHasher.hash(temporaryPassword), true);
        rememberMeTokenCleaner.removeUserTokens(target.username());

        auditLogRepository.append(AuditLog.of(
                "PASSWORD_RESET",
                actor.username(),
                actor.role().name(),
                "User",
                String.valueOf(targetUserId),
                "Mereset kata sandi akun '" + target.username() + "'"
        ));
        return temporaryPassword;
    }

    public List<AuditLog> listRecentAudit(User actor, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        if (actor.role() == Role.ADMIN) {
            return auditLogRepository.findRecent(safeLimit);
        }
        return auditLogRepository.findRecentByActor(actor.username(), safeLimit);
    }

    public AuditPage searchAudit(User actor, AuditFilter filter, int page) {
        requireAdmin(actor.role());
        int safePage = Math.max(1, page);
        String action = filter != null && filter.action() != null && !filter.action().isBlank()
                ? filter.action().trim() : null;
        String actorFilter = filter != null && filter.actorUsername() != null && !filter.actorUsername().isBlank()
                ? filter.actorUsername().trim().toLowerCase() : null;
        Instant from = filter != null ? filter.from() : null;
        Instant to = filter != null ? filter.to() : null;

        long total = auditLogRepository.count(action, actorFilter, from, to);
        int totalPages = Math.max(1, (int) Math.ceil((double) total / AUDIT_PAGE_SIZE));
        int clampedPage = Math.min(safePage, totalPages);
        int offset = (clampedPage - 1) * AUDIT_PAGE_SIZE;
        List<AuditLog> rows = auditLogRepository.search(action, actorFilter, from, to, AUDIT_PAGE_SIZE, offset);
        return new AuditPage(rows, total, clampedPage, totalPages);
    }

    public static void requireAdmin(Role actorRole) {
        if (actorRole != Role.ADMIN) {
            throw new ForbiddenActionException("Hanya Admin Sistem yang dapat melakukan tindakan ini.");
        }
    }
}
