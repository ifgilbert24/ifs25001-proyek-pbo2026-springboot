package org.delcom.ifs25001proyekpbo2026springboot.adapter.security;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.User;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class SatiUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;

    public SatiUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByUsernameOrEmail(normalized)
                .filter(User::active)
                .orElseThrow(() -> new UsernameNotFoundException("Pengguna tidak ditemukan atau nonaktif."));
        return SatiPrincipal.from(user);
    }
}
