package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
    Optional<User> findByUsername(String username);

    Optional<User> findByUsernameOrEmail(String identifier);

    Optional<User> findById(Long id);

    List<User> findAllOrderByCreatedAtDesc();

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    User save(User user);

    User update(User user);

    void updateActive(Long id, boolean active);

    void updatePasswordHash(Long id, String passwordHash, boolean mustChangePassword);

    void deleteById(Long id);

    long countActive();
}
