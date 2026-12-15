package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

public interface RememberMeTokenCleaner {
    void removeUserTokens(String username);
}
