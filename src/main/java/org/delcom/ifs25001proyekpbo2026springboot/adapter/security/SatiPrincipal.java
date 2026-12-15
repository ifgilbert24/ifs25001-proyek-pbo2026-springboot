package org.delcom.ifs25001proyekpbo2026springboot.adapter.security;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Role;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.security.Principal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public record SatiPrincipal(
        Long id,
        String username,
        String email,
        String displayName,
        Role role,
        boolean mustChangePassword,
        boolean hasPhoto
) implements UserDetails, Principal {
    @Serial
    private static final long serialVersionUID = 1L;

    public static SatiPrincipal from(User user) {
        return new SatiPrincipal(
                user.id(),
                user.username(),
                user.email(),
                user.displayName(),
                user.role(),
                user.mustChangePassword(),
                user.photoKey() != null && !user.photoKey().isBlank()
        );
    }

    public String initials() {
        String[] parts = displayName == null ? new String[0] : displayName.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "ST";
        }
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.ROOT);
    }

    public User toDomainUser() {
        return new User(id, username, email, displayName, "authenticated-session",
                role, true, mustChangePassword, null, null, null, null);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return "";
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getName() {
        return username;
    }
}
