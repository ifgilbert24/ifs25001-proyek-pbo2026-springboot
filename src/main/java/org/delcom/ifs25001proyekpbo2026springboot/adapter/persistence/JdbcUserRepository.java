package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcUserRepository implements UserRepository {
    private static final String COL_USERNAME = "username";
    private static final String COL_EMAIL = "email";
    private static final String COL_ACTIVE = "active";
    private static final String COL_PHONE = "phone";
    private static final String COL_ADDRESS = "address";
    private static final String SELECT_COLS = """
            SELECT id, username, email, display_name, password_hash, role, active,
                   must_change_password, phone, address, photo_key, created_at
            FROM users
            """;

    private static final RowMapper<User> USER_MAPPER = (rs, rowNum) -> {
        Timestamp ts = rs.getTimestamp("created_at");
        Instant createdAt = ts != null ? ts.toInstant() : Instant.now();
        return new User(
                rs.getLong("id"),
                rs.getString(COL_USERNAME),
                rs.getString(COL_EMAIL),
                rs.getString("display_name"),
                rs.getString("password_hash"),
                Role.valueOf(rs.getString("role")),
                rs.getBoolean(COL_ACTIVE),
                rs.getBoolean("must_change_password"),
                rs.getString(COL_PHONE),
                rs.getString(COL_ADDRESS),
                rs.getString("photo_key"),
                createdAt
        );
    };

    private final JdbcClient jdbcClient;

    public JdbcUserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return jdbcClient.sql(SELECT_COLS + " WHERE username = :username")
                .param(COL_USERNAME, username)
                .query(USER_MAPPER)
                .optional();
    }

    @Override
    public Optional<User> findByUsernameOrEmail(String identifier) {
        return jdbcClient.sql(SELECT_COLS + " WHERE username = :identifier OR email = :identifier")
                .param("identifier", identifier)
                .query(USER_MAPPER)
                .optional();
    }

    @Override
    public Optional<User> findById(Long id) {
        return jdbcClient.sql(SELECT_COLS + " WHERE id = :id")
                .param("id", id)
                .query(USER_MAPPER)
                .optional();
    }

    @Override
    public List<User> findAllOrderByCreatedAtDesc() {
        return jdbcClient.sql(SELECT_COLS + " ORDER BY created_at DESC, id DESC")
                .query(USER_MAPPER)
                .list();
    }

    @Override
    public boolean existsByUsername(String username) {
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM users WHERE username = :username")
                .param(COL_USERNAME, username)
                .query(Long.class)
                .single();
        return count != null && count > 0;
    }

    @Override
    public boolean existsByEmail(String email) {
        if (email == null) {
            return false;
        }
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM users WHERE email = :email")
                .param(COL_EMAIL, email)
                .query(Long.class)
                .single();
        return count != null && count > 0;
    }

    @Override
    public User save(User user) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO users (
                    username, email, display_name, password_hash, role, active,
                    must_change_password, phone, address, photo_key, created_at
                )
                VALUES (
                    :username, :email, :displayName, :passwordHash, :role, :active,
                    :mustChangePassword, :phone, :address, :photoKey, :createdAt
                )
                """)
                .param(COL_USERNAME, user.username())
                .param(COL_EMAIL, user.email())
                .param("displayName", user.displayName())
                .param("passwordHash", user.passwordHash())
                .param("role", user.role().name())
                .param(COL_ACTIVE, user.active())
                .param("mustChangePassword", user.mustChangePassword())
                .param(COL_PHONE, user.phone())
                .param(COL_ADDRESS, user.address())
                .param("photoKey", user.photoKey())
                .param("createdAt", Timestamp.from(user.createdAt()))
                .update(keyHolder, "id");

        Number key = keyHolder.getKey();
        Long generatedId = key != null ? key.longValue() : user.id();
        return new User(
                generatedId,
                user.username(),
                user.email(),
                user.displayName(),
                user.passwordHash(),
                user.role(),
                user.active(),
                user.mustChangePassword(),
                user.phone(),
                user.address(),
                user.photoKey(),
                user.createdAt()
        );
    }

    @Override
    public User update(User user) {
        jdbcClient.sql("""
                UPDATE users
                SET display_name = :displayName,
                    email = :email,
                    phone = :phone,
                    address = :address,
                    photo_key = :photoKey
                WHERE id = :id
                """)
                .param("displayName", user.displayName())
                .param(COL_EMAIL, user.email())
                .param(COL_PHONE, user.phone())
                .param(COL_ADDRESS, user.address())
                .param("photoKey", user.photoKey())
                .param("id", user.id())
                .update();
        return user;
    }

    @Override
    public void updateActive(Long id, boolean active) {
        jdbcClient.sql("UPDATE users SET active = :active WHERE id = :id")
                .param(COL_ACTIVE, active)
                .param("id", id)
                .update();
    }

    @Override
    public void updatePasswordHash(Long id, String passwordHash, boolean mustChangePassword) {
        jdbcClient.sql("UPDATE users SET password_hash = :passwordHash, must_change_password = :mustChange WHERE id = :id")
                .param("passwordHash", passwordHash)
                .param("mustChange", mustChangePassword)
                .param("id", id)
                .update();
    }

    @Override
    public void deleteById(Long id) {
        jdbcClient.sql("DELETE FROM users WHERE id = :id")
                .param("id", id)
                .update();
    }

    @Override
    public long countActive() {
        Long count = jdbcClient.sql("SELECT COUNT(*) FROM users WHERE active = TRUE")
                .query(Long.class)
                .single();
        return count == null ? 0L : count;
    }
}
