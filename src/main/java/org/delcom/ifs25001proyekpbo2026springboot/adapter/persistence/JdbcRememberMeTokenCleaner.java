package org.delcom.ifs25001proyekpbo2026springboot.adapter.persistence;

import org.delcom.ifs25001proyekpbo2026springboot.domain.port.RememberMeTokenCleaner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRememberMeTokenCleaner implements RememberMeTokenCleaner {
    private final JdbcClient jdbcClient;

    public JdbcRememberMeTokenCleaner(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void removeUserTokens(String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        jdbcClient.sql("DELETE FROM persistent_logins WHERE username = :username")
                .param("username", username)
                .update();
    }
}
